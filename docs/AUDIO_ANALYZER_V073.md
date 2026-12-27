# Analyseur musical — v0.7.3-alpha01

## Écran

Nouvel écran Compose **Analyseur musical** (`AnalyzerScreen` dans `ui/ToolsScreensV073.kt`), accessible depuis :
- la feuille « Outils » de l'interface HTML (appui long sur le logo) ;
- Paramètres → Aide & découverte → « Analyseur musical temps réel » ;
- la pile de navigation Compose (`AppScreen.ANALYZER`).

## Données affichées (toutes réelles, 5 Hz)

| Donnée | Source |
|---|---|
| Source audio active | `HubState.sourceKind` |
| BPM estimé et confiance | `SmartEngine.analyzer.current()` (`tempoBpm`, `tempoConfidence`) |
| RMS analyse / RMS sortie | `AnalysisMetrics.rmsDb` / `Levels.rms` |
| Crête échantillon | `Levels.peak` (dBFS) |
| Énergie et dynamique | `rmsDb`, `dynamicSpreadDb` |
| Densité spectrale | ratios low/mid/high |
| Détection vocale indicative | `voiceScore` et `decision.voiceConfidence` |
| Voice Anchor | `decision.voiceAnchor` |
| Dynamic Environment | `decision.dynamicEnvironment` |
| Mode, intensité, preset | `HubState.activeModeName`, `masterIntensity`, `activeProfileName` |
| SMART | `HubState.automation` |
| Normalisation | `normEnabled`, `normMode`, `normTargetLufs` |
| Limiteur (GR) | `Levels.limiterGrDb` |
| Bypass | `HubState.bypass` |
| Spectre 48 bandes | `EngineHub.copySpectrum()` |
| Dernière décision SMART | profil actif, profil précédent, motif du dernier changement, contenu estimé, raison, intensité |

## États vides et honnêteté

- Sans mesure valide : bandeau « Analyse insuffisante : aucun signal analysable… ».
- BPM sans estimation : « Analyse insuffisante ».
- True peak : l'écran n'affiche pas de valeur inventée ; il indique l'état de la protection du normaliseur. Le true peak estimé interne n'est pas exposé dans `HubState`.
- SMART inactif : « Aucune décision ».
- La mention « Détection vocale (indicative) » rappelle l'heuristique.

## Validation

Compilation Kotlin vérifiée par le build ; rendu visuel et navigation tactile NON VÉRIFIÉS (pas d'appareil/émulateur). Les valeurs sous-jacentes sont couvertes par les tests JVM de l'analyseur et de SMART.
