# Sonic Sphere — MIX engine v0.7

## Goal

Dynamic composition: the user selects several scenes; the engine crossfades between them over time.
Distinct from SMART (no signal analysis).

## Scenes

- Default catalogue of 4 scenes (Calme 3D, Rythmé 4D, Refrain 8D, Retour calme), up to 12 scenes
  (`MAX_SCENES`).
- Each scene is a named list of `LayerConfig` (real DSP layers).
- User can edit scenes, allowed/forbidden effect types, transitions, timing, intensity range,
  unpredictability, tempo (Stable/Balanced/Dynamic/Experimental), loop.

## Transitions

- Crossfade curves: Linear, Equal Power, S-Curve.
- Minimum dwell time scaled by tempo; transition duration scaled by tempo (min 250 ms).
- Anti-oscillation: next scene differs in effect set; previous scene avoided when possible.
- Pause/resume (time frozen), lock (freeze current scene), manual force scene (fast 700 ms
  crossfade), history (last 50 events).

## Engine integration

- `MixEngine.frame(nowMs)` returns a `MixFrame` (layers, scene, next scene, progress, intensity).
- `AutomationStack.mixPlan` adds quick-tone layers and keeps the A/B bypass.
- Rebuild only when the layer signature changes (`lastMixSig`).

## Persistence (v0.7)

- `MixConfig` persisted (`mix_config` key, `ProfileCodec`).
- Automation flag persisted; MIX engine restarted on process restart.

## Controls

- Start/stop/pause/resume/lock/unlock/force scene via `EngineHub` and the tools drawer
  (long-press logo), the 4×2 widget (MIX button) and the overlay (MIX button).
- No control on the seven owner-managed HTML pages (P2 gap, reported).

## Limits

- MIX start/stop not run end-to-end on the release build in v0.6.0 (engine behaviour verified by
  JVM tests: `MixEngineTest` 22 tests). v0.7 keeps the same coverage.