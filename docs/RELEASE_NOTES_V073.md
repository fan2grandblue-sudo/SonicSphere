# Notes de version — Sonic Sphere v0.7.3-alpha01

Version préliminaire (alpha), branche `v0.7.3-alpha01`. Ne fusionne pas dans `main`.

## Nouveautés

### Audio externe
- Télémétrie réelle de capture (`CaptureTelemetry` : trames capturées, underruns, latence estimée, format).
- Nouvel écran **Compatibilité audio externe** : état système, source, capture, DSP, format, fréquence, canaux, latence, permissions, motif d'incompatibilité, diagramme de diagnostic.
- Règle stricte : le DSP externe n'est affiché actif que si la capture est réellement active et sélectionnée ; l'application source n'est jamais nommée car les API publiques ne l'exposent pas.
- Capture externe toujours **bêta** : copie du son, le son original continue de jouer (écho/latence) ; les applications peuvent refuser la capture.

### Spatialisation
- **Correction 360°** : cause de saturation identifiée (absence de compensation de gain dans `ImmersiveUnit`), compensation des composantes latérales/air/réflexions, centre intact, largeur/aigus/lift réduits, réverb 6 %, crossfeed 8 %.
- Nouveau mode **HORIZON** (30e mode) : distance, absorption dans l'air, réverbération sombre discrète, diffusion Haas douce, sans mouvement.
- **AMBIENT** refondu : enveloppant, statique, sans orbite permanente ni réverbération excessive.
- **FOCUS** refondu : approche mid/side préservant le centre, spatialisation légère des côtés, clarté vocale ; aucune séparation de sources revendiquée.
- Politique de plafond clarifiée : crête échantillon ≤ 0,97 ; true peak estimé ≤ 0,975 (estimation 4×) ; bypass bit-exact.

### SMART
- **Voice Anchor** : stabilité vocale (moyenne/variance exponentielles), gel du mouvement, blocage des profils en mouvement sauf urgence.
- **Dynamic Environment** : qualification lisible énergie/dynamique/transition.
- **Explicabilité** : `previousProfile`, `lastChangeReason`, `voiceAnchor`, `voiceConfidence`, `dynamicEnvironment` dans `SmartDecision`.

### Analyseur
- Nouvel écran **Analyseur musical** : BPM et confiance, RMS analyse/sortie, crête, énergie, dynamique, densité spectrale, détection vocale indicative, Voice Anchor, Dynamic Environment, mode, intensité, preset, SMART, normalisation, réduction du limiteur, bypass, spectre 48 bandes, dernière décision SMART. États « Analyse insuffisante » explicites.

## Conservé de la V0.7.2
Normalisation EBU R128 (OFF/TRACK/SMART), volume logiciel 0–150 %, limiteur final, étage de sortie, bypass bit-exact, six visualisations, navigation HTML/Compose, MIX, SMART, profils (import/export/persistance), Auto EQ 10 bandes, lecteur interne, widget, overlay.

## Non inclus (documenté, non simulé)
- Réduction de la latence des visualisations (audit seulement).
- Presets à champs dédiés et nouvel écran de gestion (système existant conservé).
- Égaliseur 5/15 bandes avec préamplification (EQ 10 bandes existant conservé).
- Transitions intelligentes paramétrables supplémentaires.
- Comparaison A/B dédiée (mécanisme A/B existant conservé).
- Validation appareil (Pixel 6a) : capture réelle avec apps tierces, écoute, latence, CPU.

## Build et signature
APK Release signé **localement** (pas par GitHub Actions : secrets de signature absents). Voir `docs/releases/v0.7.3-alpha01.md` pour SHA-256, taille et provenance.
