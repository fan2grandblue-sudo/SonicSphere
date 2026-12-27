# Architecture — v0.7.3-alpha01

## Chaîne audio

```
Source (démo synthé / sinus / WAV / lecteur interne Media3 / capture externe)
      │  SourceKind + AudioSource
      ▼
AudioCapture (uniquement externe, bêta)
      │  ExternalCapture : AudioRecord PCM16 stéréo → ring 2 s → read()
      ▼
PlaybackThread (EngineHub) ──► SignalAnalyzer / SmartEngine (analyse, hors thread audio)
      │                                   │
      │                                   ▼
      │                        SmartEngine.tick() (thread contrôle 20 Hz)
      │                        règles + hystérésis + Voice Anchor + Dynamic Environment
      ▼
EngineCore (DSP commun interne/externe)
  graphe de couches (spatialisation, réverb, EQ, dynamique, 360°, etc.)
  → normalisation EBU R128 → volume logiciel 0–150 % → bypass → limiteur final (0,97) → sortie
      │
      ├──► télémétrie (levels, CPU, latence, spectre 48 bandes, waveform)
      └──► UI Compose / WebView → Visualisation Engine
```

## Séparation des responsabilités

- **`audio/CaptureController.kt`** : `CaptureStatus`, `ExternalCapture`, `CaptureTelemetry`. Ne connaît ni l'UI ni le DSP.
- **`service/AudioService.kt`** : service de premier plan `mediaPlayback|mediaProjection`, orchestration du consentement.
- **`service/EngineHub.kt`** : façade unique ; état immuable `HubState`, thread de contrôle (`tick`), thread audio, persistance, télémétrie (`captureTelemetry()`).
- **`core/engine/EngineCore.kt`** : moteur DSP, plan compilé immuable, fondu anti-clic, limiteur final.
- **`core/spatial/Spatial.kt`** : primitives binaurales, `ImmersiveUnit` (360°).
- **`core/modes/Modes.kt`** : catalogue de 30 modes (presets de couches).
- **`core/smart/SmartEngine.kt`** : `SignalAnalyzer`, règles, hystérésis, Voice Anchor, Dynamic Environment.
- **`ui/ToolsScreensV073.kt`** : écrans `ExternalAudioScreen` et `AnalyzerScreen`, branchés dans `SonicAppRoot` (pile de navigation) et la feuille Outils de `PlasmaScreen`.

## Flux externes

1. L'utilisateur demande la permission micro puis le consentement MediaProjection.
2. `AudioService` passe au premier plan, `EngineHub.beginCaptureInternal` démarre `ExternalCapture`.
3. Le thread `sonic-capture` (priorité audio) lit `AudioRecord`, convertit en flotteurs et remplit le ring.
4. `PlaybackThread` lit le ring et envoie le flux dans `EngineCore` comme n'importe quelle source.
5. `CaptureTelemetry` expose trames, underruns, latence estimée ; l'état DSP externe n'est actif que si la capture est active et sélectionnée.

Aucune dépendance circulaire : l'UI lit `HubState` et la télémétrie, n'accède jamais aux unités DSP internes.

## Threads

- Thread audio : `EngineCore.render`, `SignalAnalyzer.analyze`, `ExternalCapture.read` (verrou court).
- Thread contrôle : `EngineHub.tick` (SMART, compilation des plans), persistance.
- Thread capture : `sonic-capture`, priorité audio.
- UI : Compose + WebView ; ne bloque jamais le thread audio.

## Non modifié / limites

- Le moteur de visualisation (FFT → bridge → canvas) est inchangé.
- Les transitions intelligentes paramétrables et l'égaliseur 5/15 bandes ne sont pas implémentés dans cette version.
