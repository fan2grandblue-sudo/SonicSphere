# AUDIT INITIAL — MISSION IA MUSICALE & CAPTURE AUDIO EXTERNE

Base d'audit : `v0.10.0-alpha01` (arbre local = tag publié `20e0c81`). État au moment de la mission : `v0.11.0-alpha01` (développement, non publié).

## 1. Branches, tags, commits

- Branche locale de travail : `v0.9.0-alpha01` (HEAD = `4dcce69`, arbre identique au tag `v0.10.0-alpha01`).
- `main` (origin) = `95da1de` (état v0.8.0 docs). `main` ne contient pas le code v0.9/v0.10 (AiAnalysis.kt absent).
- Tags publiés : jusqu'à `v0.10.0-alpha01` (`20e0c81`).
- Aucune fusion aveugle effectuée. Le travail v0.11 est commité sur la branche de release, comme pour v0.10.

## 2. Chemin audio local

- `Media3 ExoPlayer` (lecture intégrée) → `DspAudioProcessor` → `EngineCore` → sortie.
- `SignalAnalyzer` (audio thread, FFT/hop) publie `AnalysisMetrics` → `SmartEngine` (control thread, ~50 ms) → `ArtisticDirector` → `AutomationStack` → `EngineCore`.
- Capture externe : `ExternalCapture` (AudioPlaybackCapture, ring buffer) → lu comme source `EXTERNAL_CAPTURE` → même `EngineCore`.
- IA : `AiAnalysisHost` (worker thread) → `AiHypotheses` → `MusicalUnderstandingEngine` → `ArtisticDirector`.

## 3. Fonctionnel vs préparatoire vs inachevé

| Composant | État |
|---|---|
| Media3 lecture intégrée | Fonctionnel |
| DspAudioProcessor / EngineCore | Fonctionnel |
| SignalAnalyzer / SMART | Fonctionnel (heuristique) |
| ArtisticDirector / ArtisticState | Fonctionnel |
| AiAnalysisHost | Fonctionnel (hôte), sans modèle jusqu'à v0.10 |
| ExternalCapture (AudioPlaybackCapture) | Fonctionnel en copie additive (bêta) |
| Remplacement audio externe (silencieux source) | Non possible via API publique — documenté |
| Modèle ML embarqué | v0.11 : YAMNet TFLite intégré (voir AI_MODEL_COMPARISON) |
| Tests appareil / écoute | Non réalisés (pas d'appareil) |

## 4. Dettes techniques de départ

- Aucun modèle ML embarqué jusqu'à v0.10 (`NO_MODEL` normal).
- Capture externe = copie additive : son original toujours audible, risque d'écho.
- Aucune mesure CPU/RAM/latence sur appareil cible.
- `main` désynchronisé du code (docs seulement).

## 5. Responsabilités par composant (vérifié dans le code)

- `core/smart/AiAnalysis.kt` : `AiAnalysisHost`, `AiHypotheses`, `AiAvailability`.
- `core/smart/ArtisticDirector.kt` : `MusicalUnderstandingEngine`, `ArtisticDirector`, `ArtisticState`, interface `AiMusicModel`.
- `core/smart/SmartEngine.kt` : `AnalysisMetrics`, `SignalAnalyzer`, `SmartEngine`, `SmartConfig`.
- `audio/CaptureController.kt` : `ExternalCapture`, `CaptureStatus`.
- `core/audio/CaptureReliability.kt`, `CaptureDiagnostics.kt` : machine d'état et diagnostic 9 étapes.
- `service/EngineHub.kt` : orchestration, attachement du modèle YAMNet.