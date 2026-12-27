# Sonic Sphere — Architecture v0.7

## Shape (unchanged from v0.6)

```
home/modes/studio/presets/visualizer/settings/widget.html (verbatim assets + bridge.js)
   <-> PlasmaBridge <-> PlasmaControl <-> EngineHub (control thread)
        <-> EngineCore (DSP, 48 kHz stereo PCM16)
        <-> MusicController -> MusicService (Media3 MediaSessionService)
              -> DspAudioProcessor -> PcmDspStage (sinc resampler) -> EngineCore
        <-> SmartEngine, MixEngine, profile store
```

Automation (NONE / MIX / SMART) is now persisted across process restarts.

## Modules

- **Audio Engine** = `EngineCore` (48 kHz, 256-frame blocks, allocation-free render path,
  look-ahead limiter, A/B 64-frame alignment, 4 ms plan crossfade).
- **DSP Engine** = `core/dsp/*` (biquads, dynamics, auto-EQ, space, sinc resampler).
- **Spatial Engine** = `core/spatial/*` (SpatialUnit HRTF-lite, AmbisonicsUnit FOA,
  ImmersiveUnit "360 (Atmos-inspired)", OrbitTrajectory).
- **MIX Engine** = `core/mix/MixEngine` (state machine, transitions, scenes, loop, pause/lock).
- **SMART Engine** = `core/smart/SmartEngine` (real PCM analysis, classification, adaptation).
- **Audio Capture / Integration** = `audio/CaptureController` + `ExternalCapture`
  (AudioPlaybackCapture, beta, consent required).
- **Preset Manager** = `core/profiles/ProfileStore` + persistence.
- **Widget** = `widget/SonicWidgetProvider` (+ wide) + `WidgetRenderer`.
- **Overlay** = `overlay/OverlayService`.
- **Visualizer** = `assets/plasma` canvases driven by real spectrum/RMS/peak/onset.

## Threading

Public methods may be called from any thread; mutations run on a single daemon control thread
(`sonic-control`). The audio thread only touches `EngineCore.render`, the signal source and the
capture ring. SMART analysis reset is audio-thread safe (volatile flag, drained in `analyze()`).

## Persistence (v0.7 additions)

- `automation` (NONE/MIX/SMART) in `sonic_sphere_prefs`.
- Engine objects restarted in `EngineHub.init()` when restoring MIX/SMART.
- `saveSettings()` called on every automation transition.