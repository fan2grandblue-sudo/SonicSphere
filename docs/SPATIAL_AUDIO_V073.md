# Spatialisation — v0.7.3-alpha01

## Correction du mode 360°

### Cause de la saturation (audit)

`ImmersiveUnit.process` (dans `core/spatial/Spatial.kt`) élargissait les médiums (×1 + 0,35·w) et les aigus (×1 + 1,1·w) **sans compensation**, ajoutait un lift d'air jusqu'à +3,5 dB, des réflexions jusqu'à 0,42·send doublées (+0,5·ref en L), puis le mode ajoutait 12 % de réverbération et 25 % de crossfeed. Sur un mix dense, le niveau avant limiteur dépassait largement le plafond : le limiteur travaillait en permanence, ce qui produisait l'écrasement et la saturation perçue.

### Correctifs

- `ImmersiveUnit` : `midWidth = 1 + 0,28·w`, `highWidth = 1 + 0,55·w` (max ×1,47), lift d'air plafonné à **+2,4 dB**, réflexions 0,32.
- Compensation `comp = 1 / (1 + 0,22·w)` appliquée aux composantes **latérales, air et réflexions** uniquement. Le centre (low + mid) reste intact : un signal mono ou des basses centrées ne perdent pas de niveau (test `SpatialTest`).
- Mode `IMMERSIVE_360` : Immersive mix 1,0 (largeur 0,85, air 0,45, réflexions 0,4), crossfeed 0,08, réverbération 0,06. L'élargissement stéréo reste effectif (test `RealMusicDspTest` : side/mid > dry − 1 dB sur 7 morceaux) mais sans gonflement artificiel.
- Intensité : `masterIntensity` (0–150 %) multiplie le mix des couches ; sur 360°, 0–100 % règle le taux d'effet, au-delà de 100 % le mix est borné à 1,0 (pas de gain caché). L'intensité est réglable dans l'interface principale et dans l'écran Analyseur.
- Limiteur final : crête échantillon ≤ 0,97 (voir politique ci-dessous).

### Politique de plafond

| Grandeur | Valeur | Rôle |
|---|---|---|
| Crête échantillon | ≤ 0,97 | plafond du limiteur final (et safety clamp), marge 0,03 avant 0 dBFS |
| True peak estimé (oversampling 4×) | ≤ 0,975 toléré | estimation, peut dépasser la crête échantillon de ~0,005 ; ce n'est pas un dépassement du limiteur |
| Bypass | bit-exact | chemin neutre inchangé, aucun limiteur inséré |

Le test `LoudnessNormalizationTest` utilise 0,975 comme borne de sécurité pour le true peak estimé ; les tests de limiteur utilisent 0,97 (+1e-4). Aucune réduction du chemin neutre n'a été introduite.

## Modes spatiaux

### HORIZON — son lointain (nouveau, 30e mode)

Identité : paysage sonore lointain, naturel, sans rotation. Couches :
- `BINAURAL` 55 % (mix −1 dB) : `distance 0,55` → atténuation et absorption dans l'air (assombrissement progressif), `width 0,72`, `hrtf 0,4`, `elevation 0,04`, `focus 0,1`.
- `HAAS_SPACE` 10 % : diffusion douce, délai 24 ms.
- `REVERB` 16 % : `room 0,70`, `damping 0,72` (réverbération sombre, pas cathédrale), `preDelay 42 ms`.
- `CROSSFEED` 20 % : préserve la lisibilité vocale au centre.
- Aucun LFO/orbite. Limite documentée : sur un mix stéréo, il s'agit d'une simulation psychoacoustique, pas d'une séparation de sources.

### AMBIENT — enveloppant (refondu)

Ancienne définition : orbite lente 0,035 Hz + réverb 30 % → mouvement permanent et caractère trop réverbéré. Nouvelle définition : `IMMERSIVE` 60 % (largeur 0,72, air 0,35, réflexions 0,42), `SPATIAL_3D` statique 35 % (largeur 0,45, profondeur 0,20, `stereoKeep 0,6`), `REVERB` 16 % (room 0,74, damping 0,5, preDelay 30 ms). Aucune rotation artificielle. Les mouvements doux optionnels ne sont pas activés dans cette version.

### FOCUS — préservation de la voix (refondu)

Ancienne définition : clarté vocale + compresseur + crossfeed, sans spatialisation. Nouvelle définition : approche mid/side — `IMMERSIVE` 35 % (largeur 0,32) : le centre reste ancré, seuls les côtés sont légèrement élargis ; `SPATIAL_3D` 25 % avec `stereoKeep 0,82` ; `VOCAL_CLARITY` 40 % ; `COMPRESSOR` 25 % ; `CROSSFEED` 30 %. Aucune séparation vocale n'est revendiquée : c'est une heuristique stéréo documentée.

## Validation

- JVM : `ModeCatalogTest` (30 modes), `ModeDistinctnessTest` (tous les modes diffèrent du bypass), `SpatialValidationTest`, `RealMusicDspTest` (7 morceaux, crêtes, élargissement 360°), `V073FeaturesTest` (360° ≤ 0,9701 crête sur signal dense mono/stéréo, HORIZON sans orbite et réverb amortie, FOCUS mid/side).
- Écoute réelle, comparaison à volume perçu équivalent avec OFF sur le morceau de référence : **NON VÉRIFIÉE** (pas de sortie audio ni d'appareil).
