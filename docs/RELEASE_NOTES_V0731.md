# Notes de version — Sonic Sphere v0.7.3.1-alpha01

Version de stabilisation (alpha), branche `v0.7.3.1-alpha01`. Aucune fusion dans `main`.

## Corrigé

- **Voice Anchor / cohérence SMART** : toutes les décisions de `SmartEngine.tick()` passent par `decorate()` (source de vérité unique) et exposent des valeurs actualisées de `voiceAnchor`, `voiceConfidence`, `dynamicEnvironment`, `previousProfile`, `lastChangeReason`, `freezeMotion`, `environmentDepth/Width/Diffusion`, `pendingProfile`. Chemins couverts : analyse invalide, première décision, profil verrouillé, profil identique, nouveau candidat, changement accepté, changement différé.
- **Capture externe** : machine à états réelle `CaptureReliability` (INACTIVE, SESSION_STARTED, PCM_RECEIVING, PCM_SILENT, DSP_PROCESSING, NO_AUDIO, ERROR, UNSUPPORTED). « Traitement DSP actif » exige des trames réellement consommées par le moteur, pas seulement `AudioRecord` démarré. Un flux silencieux reste du PCM valide.
- **Télémétrie PCM** : RMS/crête du flux reçu, overruns, occupation du ring, trames consommées par le DSP, horodatage de dernière trame et de dernière consommation, latence estimée.
- **Dynamic Environment** : n'est plus seulement descriptif. Cibles lissées de profondeur/largeur/diffusion issues de l'énergie, la dynamique, la densité spectrale et les transitions ; rendu par une couche `SPATIAL_3D` discrète (`smart_dynamic_env`, mix ≤ 0,30) ajoutée par `AutomationStack.smartPlan()`. Sous Voice Anchor : largeur ×0,35, profondeur ×0,65, diffusion ×0,6.
- **Visualisations** : cadence d'envoi Kotlin → WebView portée de 15 Hz (66 ms) à ~30 Hz (33 ms), alignée sur le canvas (30 FPS) et le hop d'analyse (~43 ms) ; horodatages `sentAtMs` / `recvAtMs` ajoutés pour mesurer la latence sur appareil.

## Ajouté

- 9 tests JVM `V0731StabilizationTest` (machine à états capture, cohérence Voice Anchor sur tous les chemins, relâchement, Dynamic Environment, fréquence des changements SMART, 360° mono/stéréo/voix/basses/dense, HORIZON, AMBIENT, FOCUS).
- Écran Compatibilité audio externe : état réel du pipeline, session, DSP, trames PCM/DSP, dernière trame, RMS/crête, ring, underruns/overruns, diagnostic enrichi.
- Analyseur : profondeur/largeur/diffusion de l'environnement, prochaine évolution possible (`pendingProfile`).
- Documentation : `SMART_STABILIZATION_V0731.md`, `VOICE_ANCHOR_VALIDATION_V0731.md`, `EXTERNAL_CAPTURE_RELIABILITY_V0731.md`, `PCM_TELEMETRY_V0731.md`, `SPATIAL_AUDIO_VALIDATION_V0731.md`, `VISUALIZATION_LATENCY_V0731.md`, `OPEN_SOURCE_RESEARCH_V0731.md`, `TEST_REPORT_V0731.md`, checklist Pixel 6a, notes de release.

## Conservé

Normalisation EBU R128 (OFF/TRACK/SMART), volume 0–150 %, limiteur (crête 0,97), bypass bit-exact, EQ 10 bandes, presets, MIX, 30 modes, analyseur, navigation, six visualisations, persistance, lecteur interne, service audio.

## Non inclus / non vérifié

- Validation Pixel 6a : capture PCM réelle, écoute, latence, CPU/batterie, interruptions (checklist fournie).
- Mesure physique de la latence des visualisations (seule la cadence a été corrigée et horodatée).
- Identité de l'application source et suppression du son original : impossibles avec les API publiques.
- Presets avancés, égaliseur 5/15 bandes, transitions paramétrables, comparaison A/B dédiée : reportés.

## Build

APK Release signé localement ; pas produit par GitHub Actions (secrets de signature absents). Détails : `docs/releases/v0.7.3.1-alpha01.md`.
