# Audio spatial

Ce document décrit ce que Sonic Sphere fait réellement en spatialisation, sans exagérer ni revendiquer de norme ou de certification.

## 1. Terminologie honnête

**3D, 4D, 8D et 16D ne sont pas des formats normalisés ni des dimensions physiques.** Ce sont des noms de profils créatifs Sonic Sphere. Chaque profil correspond à un traitement distinct et mesurable :

| Profil | Traitement réel |
|---|---|
| 3D Spatial | Source statique, largeur stéréo conservée, ITD/ombre de tête partielles, profondeur par distance, crossfeed |
| 4D Motion | Orbite lente (0,11 Hz par défaut) : position, profondeur, élévation évoluant dans le temps |
| 8D Orbit | Orbite complète plus rapide (0,18 Hz), profondeur accentuée, irrégularité, synchro rythmique optionnelle |
| 16D Multilayer | 4 couches spatiales indépendantes simultanées (vitesses 0,07 / 0,13 / 0,21 / 0,31 Hz, phases et profondeurs différentes) — pas 16 dimensions |
| Immersive 360 (Atmos-inspired) | Élargissement par bandes, air dans les aigus, réflexions précoces amorties — **profil indépendant non certifié Dolby**, aucun décodage Dolby Atmos |
| Binaural | Modèle binaural « HRTF-lite » : ITD, ombre de tête, distance, élévation |
| Ambisonics FOA | Encodage/décodage Ambisonics du premier ordre (W/X/Y), rotation, enceintes virtuelles binaurales ou décodage stéréo |

**Séparation de sources** : Sonic Sphere traite le mix stéréo disponible. Il ne sépare pas les instruments ni les objets sonores d'un mix stéréo (aucune séparation aveugle n'est implémentée et aucun traitement ne prétend le faire).

**Dolby** : Dolby et Dolby Atmos sont des marques de Dolby Laboratories. Sonic Sphere n'est ni affilié, ni certifié, ni approuvé par Dolby. Le profil demandé est proposé sous le nom « Immersive 360 (Atmos-inspired) » avec l'avertissement affiché dans l'application. Il ne décode aucun flux Dolby Atmos (ni E-AC-3 JOC, ni AC-4, ni aucun format propriétaire).

## 2. Panneur binaural « HRTF-lite » (`SpatialUnit`)

Voir `core/spatial/Spatial.kt`. Le panneur traite des sous-blocs de 64 échantillons ; la position est recalculée à chaque sous-bloc.

### Étapes

1. **Monophonisation partielle** : `src = M + S × stereoKeep` où `M = (L+R)/2`, `S = (L−R)/2`. `stereoKeep` = 0 pour une source ponctuelle, 0,55 pour 3D (stéréo conservée).
2. **Indice d'élévation** : bande « air » (source − passe-bas 7 kHz) × 0,45 × élévation, ajoutée avant le pan.
3. **Panoramique à puissance constante** : `gL = √2·cos((p+1)·π/4)`, `gR = √2·sin((p+1)·π/4)` avec `p = sin(azimut) ∈ [−1, 1]` ; centre = 1,0 par oreille, bord = 1,414.
4. **ITD** : retard de l'oreille opposée jusqu'à 0,68 ms × |p| × `hrtf` (lecture fractionnaire interpolée dans un anneau de 256 échantillons).
5. **Ombre de tête** : filtre 1er ordre sur l'oreille opposée, coupure `18 000 − (18 000 − 1 300)·|p|·hrtf` Hz.
6. **Distance** : atténuation `1 / (1 + 1,7·d)` (≈ −8,6 dB à d = 1) et absorption dans l'air (passe-bas `19 000 − (19 000 − 3 200)·d` Hz).

### Ce que ce n'est pas

- Ce n'est **pas** un jeu de mesures HRTF (pas de fonction de transfert individuelle, pas de convolution SOFA). La localisation avant/arrière est approximative ; la tête n'est pas suivie (pas de head tracking).
- L'élévation est suggérée par le contenu aigu, pas par une élévation HRTF mesurée.

### Trajectoires (`OrbitTrajectory.pose`)

Pour une couche mobile : `w = 2π·speed·t` (speed en Hz, période = 1/speed).
- azimut = `phase + w + 0,6·wobble·sin(0,37·w + 1,7·phase)` puis mappé en panoramique `sin(az)·radius` → angle ±π/2.
- distance = `base + depth·(0,5 − 0,5·cos(2(w + phase/2))) + 0,1·wobble·sin(0,61·w)`.
- élévation = `amount·sin(w + 0,8·phase)`.
- Vitesse effective : `speed × (1 + 0,7·rhythm·pulse)` où `pulse` provient des transitoires détectés en mode SMART (0 si SMART inactif). La « synchronisation rythmique » n'a donc d'effet que lorsque SMART est actif et estime un tempo fiable.

### Couches statiques

- `SPATIAL_3D` : `focus ∈ [−1,1]` → azimut `focus·π/2`, élévation, distance = « depth », `stereoKeep = width`, `hrtf`.
- `BINAURAL` : `focus`, élévation, distance, `stereoKeep = 0,35·width`, `hrtf` (1 par défaut).

## 3. Immersive 360 (`ImmersiveUnit`)

Traitement 3 bandes d'un signal stéréo :

1. `M = (L+R)/2`, `S = (L−R)/2`.
2. Graves : `lowM = LP 240 Hz(M)` — restent au centre. Le côté est filtré passe-haut à 220 Hz (`bassMonoHz`) : aucun grave dans le côté.
3. Médiums : `midM = BP 240–3 500 Hz(M)`, `midS = LP 3500(HP 240(S))`, élargis par `1 + 0,35·width` (×1,26 à width 0,6 ; ×1,35 à width 1).
4. Aigus : `highM = HP 3 500 Hz(M)` avec lift jusqu'à +3,5 dB (`air`) plus une part d'« air » (source − LP 7 kHz), `highS = HP 3 500(S)`, élargis par `1 + 1,1·width` (×1,83 à width 0,75 ; ×2,1 à width 1).
5. Réflexions précoces : envoi mono `(midM + highM)/2` dans une ligne de 2048 échantillons, lue à 12,5 ms et 21,3 ms (0,6/0,4), amortie à 5,2 kHz, gain `0,42·reflections`, sans réinjection. La réflexion est ajoutée à gauche et retranchée à droite (et croisée à 0,5/0,15) pour créer de l'enveloppement.

Effet mesurable : le ratio side/mid augmente dans les médiums/aigus, les graves restent centrés, la corrélation L/R diminue modérément.

## 4. Ambisonics du premier ordre (`AmbisonicsUnit`)

- **Encodage** : le stéréo est traité comme deux ondes planes virtuelles à −45° (gauche) et +45° (droite) :
  `W = 0,7071·(L+R)`, `X = 0,7071·(L+R)`, `Y = 0,7071·(R−L)` ; `Z` (vertical) non utilisé.
- **Convention** : B-format du premier ordre, ACN (W, Y, Z), normalisation SN3D (2D : W, X, Y).
- **Rotation** autour de l'axe vertical d'un angle `φ = 2π·rotationSpeed·t` : `X' = X·cosφ − Y·sinφ`, `Y' = X·sinφ + Y·cosφ`.
- **Décodage** vers deux enceintes virtuelles à ±α (`speakerAngle`, 0,35…2,2 rad) :
  `Lspk = 0,7071·W + X'·cosα − Y'·sinα`, `Rspk = 0,7071·W + X'·cosα + Y'·sinα`.
- **Sortie** : si `binaural = 1`, chaque enceinte virtuelle passe par un panneur binaural persistant (azimut −α / +α, HRTF 0,85, distance 0,15) puis mélange croisé 0,35. Si `binaural = 0`, sortie stéréo directe `(Lspk, Rspk)`.

**Limites** : ordre 1 uniquement, 2D (pas de Z), pas de lecture/écriture de fichiers AmbiX, pas de décodage de contenu multicanal, pas de sortie vers plus de deux enceintes virtuelles.

## 5. Composition parallèle

Plusieurs producteurs spatiaux peuvent tourner ensemble (ex. `Cinema` = 3D 60 % + Immersive 35 %, `16D` = 4 couches). Le mélange est :

```
sortie = entrée × max(0, 1 − Σ mix_i) + Σ (traité_i × mix_i × gain_i)
```

Conséquences :
- Si Σ mix ≤ 1, le niveau direct diminue à mesure que le spatial augmente.
- Si Σ mix > 1, le signal direct disparaît ; le détecteur de conflits émet `SPATIAL_STACK` au-delà de 1,25 et propose de normaliser.
- Chaque producteur a son propre état (lignes de retard, filtres) ; il n'y a pas d'allocation au changement de couche.

## 6. Visualiseur

Le visualiseur lit `EngineCore.copySources()` (types, mix, azimut, élévation, distance réels des producteurs actifs, calculés au temps courant du moteur) et `copySpectrum()` (48 bandes log de 30 Hz à 18 kHz issues de la FFT 1024 du signal de sortie). Il n'invente aucune source : une seule sphère est affichée par producteur actif, sans prétendre séparer des instruments. Détail UI : `docs/OVERLAY_AND_WIDGET.md` et code `ui/`.

## 7. Pistes d'amélioration

Voir `docs/ROADMAP.md` : HRTF mesuré (SOFA, ex. MIT KEMAR avec attribution), Ambisonics d'ordre supérieur, suivi de tête, rendu multicanal. Ces éléments ne sont **pas** implémentés aujourd'hui.
