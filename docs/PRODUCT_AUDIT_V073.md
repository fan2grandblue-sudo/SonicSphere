# Audit produit — Sonic Sphere v0.7.3-alpha01

Date : 26 décembre 2026. Référence de départ : branche/tag `v0.7.2-alpha01` (commit `0c29b5b` local, arbre identique à la release publiée). Branche de travail : `v0.7.3-alpha01`. Aucun appareil physique Pixel 6a ni émulateur disponible dans cet environnement.

## 1. Anomalies examinées et causes réelles

| # | Anomalie | Cause identifiée dans le code | Traitement v0.7.3 | État |
|---|---|---|---|---|
| 1 | Traitement externe BLOCKED | `AudioPlaybackCapture` ne fournit qu'une **copie** PCM du mix de l'application source ; l'application source continue de jouer (pas d'API publique pour la couper ou la remplacer). Les apps peuvent refuser la capture (`allowAudioPlaybackCapture=false`, policy, usage non MEDIA/GAME/UNKNOWN). Le code bêta V0.7.2 existait déjà (`CaptureController.kt`, service premier plan `mediaPlayback|mediaProjection`). | Télémétrie de capture réelle, écran « Compatibilité audio externe » avec état réel, motif d'incompatibilité, diagnostic, règle stricte : DSP externe marqué actif **uniquement** si capture ACTIVE + source `EXTERNAL_CAPTURE`. | PARTIALLY VERIFIED / BLOCKED sur appareil |
| 2 | Saturation 360° | `ImmersiveUnit` élargissait les aigus jusqu'à ×2,1 et les médiums ×1,35, avec lift +3,5 dB et réflexions doublées (0,42 + 0,5), **sans compensation de gain**. Le mode ajoutait 12 % de réverb, 25 % de crossfeed (qui réduit le côté) et un mix 1,0, poussant le limiteur en permanence. | Compensation de gain sur les composantes latérales/air/réflexions (centre intact), largeur médiums ×1,24 / aigus ×1,47, lift plafonné +2,4 dB, réflexions 0,32. Nouveau mix 360° : Immersive 1,0 ; crossfeed 0,08 ; réverb 0,06. Intensité globale 0–100 % via `masterIntensity`. | JVM ONLY (tests crête/RMS/élargissement) ; écoute NOT VERIFIED |
| 3 | Peu de changements de preset SMART | Hystérésis existante (hold 1200 ms, dwell 4500 ms, anti-oscillation), mais décisions peu explicables et aucun blocage lié à la voix ; les profils vocaux n'étaient pas priorisés pendant les phrases stables. | Voice Anchor (analyse de stabilité vocale, blocage des profils en mouvement, gel du mouvement), Dynamic Environment (énergie/dynamique/transition), motifs de changement horodatés dans `SmartDecision.lastChangeReason`, `previousProfile`, `voiceConfidence`, écran Analyseur. Les seuils d'hystérésis existants sont conservés. | JVM ONLY |
| 4 | Instabilité de la voix dans SMART | `voiceScore` instantané sans mémoire de stabilité ; `MOTION_4D`/`ORBIT_8D` pouvaient être choisis sur passage vocal. | Voice Anchor : moyenne/variance exponentielles de `voiceScore` sur le thread de contrôle (jamais le thread audio), confiance = présence × stabilité, blocage des transitions vers `MOTION_4D`/`ORBIT_8D` sauf urgence (clipping/silence). | JVM ONLY |
| 5 | Retard des particules 3D | Chaîne existante : analyse FFT par blocs, publication `spectrumSeq`, lecture par `PlasmaScreen`/bridge à la fréquence de rendu, lissage côté canvas. Aucune mesure sur appareil n'est disponible ; aucune modification de la chaîne de visualisation n'a été faite dans cette version. | Non corrigé. La cause exacte (fréquence de publication, latence WebView ou lissage du canvas) n'est pas isolable sans appareil. | NOT VERIFIED / non réalisé |
| 6 | Synchronisation des visualisations | Données réelles déjà branchées en V0.7.2 ; pas de nouvelle vérification visuelle. | Inchangé. | NOT VERIFIED |
| 7 | Gain staging normalisation → volume → spatialisation → limiteur | Ordre V0.7.2 : normalisation → volume → bypass → limiteur final ; le limiteur est commun au plan compilé (`limiter.ceiling = pl.limiterCeiling`). La saturation 360° venait du gain excessif **avant** limiteur (point 2). | Gain staging 360° corrigé ; ordre conservé ; tests de non-régression volume/normalisation/limiteur. | JVM ONLY |
| 8 | Plafond 0,97 vs mesure 0,975 | 0,97 = plafond **crête échantillon** du limiteur (`EngineParams.limiterCeiling`, appliqué aussi par le safety clamp). 0,975 = tolérance des tests de normalisation pour le **true peak estimé** (surestimation de l'oversampling 4×). Ce n'est pas un dépassement du limiteur en crête échantillon. | Politique documentée : crête échantillon ≤ 0,97 ; true peak estimé ≤ 0,975 en sortie de normalisation ; marge de 0,02 avant 0 dBFS-pleine échelle (1,0) ; bypass bit-exact inchangé. Test dédié ajouté. | JVM ONLY |
| 9 | Performances / allocations | Thread audio : buffers préalloués, ring capture 2 s, `read()` sous verrou court ; `SignalAnalyzer` sans allocation par hop ; `ImmersiveUnit` sans allocation. Aucune mesure CPU/mémoire sur appareil. | Pas de nouvelle allocation dans `ImmersiveUnit`. | NOT VERIFIED (mesures appareil) |
| 10 | Synchronisation HTML/Compose | Pont JSON existant, deux nouveaux écrans Compose accessibles via la feuille Outils et Settings Compose. Pas de test tactile. | Écrans ajoutés, navigation non testée sur appareil. | PARTIALLY VERIFIED |

## 2. Périmètre réellement livré

- Correction du gain staging 360° et politique de plafond documentée.
- Mode **HORIZON** (30e mode), refonte **AMBIENT** (sans orbite permanente) et **FOCUS** (mid/side, centre préservé).
- SMART : Voice Anchor, Dynamic Environment, traçabilité des décisions (`previousProfile`, `lastChangeReason`).
- Télémétrie de capture externe (trames, underruns, latence estimée) et écran **Compatibilité audio externe** avec diagnostic.
- Écran **Analyseur musical** (BPM, confiance, énergie, spectre 48 bandes, dynamique, Voice Anchor, Dynamic Environment, normalisation, limiteur, source).
- 6 nouveaux tests JVM (`V073FeaturesTest`) + mises à jour de comptage catalogue (30 modes).

## 3. Non réalisé dans cette version (documenté, non simulé)

- Presets personnalisables étendus (le système V0.7.2 existant — création/édition/suppression/import/export, profils système protégés — est conservé ; pas d'ajout de champs profondeur/largeur/diffusion dédiés ni de nouvelle UI).
- Égaliseur 5/10/15 bandes indépendant avec préamplification (l'égaliseur graphique 10 bandes existant `CUSTOM_EQ` dans Studio est conservé).
- Transitions intelligentes paramétrables supplémentaires (le fondu anti-clic existant et les transitions MIX sont conservés).
- Réduction de la latence des visualisations.
- Comparaison A/B loudness-matched dédiée (le mécanisme A/B et le loudness match existants sont conservés).
- Validation instrumentée, tactile, écoute et latence réelle sur Pixel 6a.
