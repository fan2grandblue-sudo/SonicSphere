# Sonic Sphere v0.7.1-alpha01 — Architecture

Date: 26/12/2026 · base `v0.7.0-alpha01` (`a880b23`) · branch `v0.7.1-alpha01` ·
versionName `0.7.1-alpha01` · versionCode 10.

## 1. Overview (unchanged core)

```
                 ┌──────────────────────────── EngineHub (control thread) ───────────────────────────┐
 Android UI ──▶  │ selectMode() MIX start/stop SMART start/stop settings  profiles  widget/overlay     │
 widget/overlay  │        │                                                                          │
 SharedPrefs ◀──▶│ loadSettings()/saveSettings()  ◀── ProfileCodec (profiles, layers, MIX, SMART,    │
                 │                                         automation runtime state)                 │
                 │        │ post() single control thread, tick() every 50 ms                         │
                 │        ▼                                                                          │
                 │  SpatialSelection (pure)   AutomationStack (pure)   MixEngine   SmartEngine      │
                 └───────────────────────────────────────┬──────────────────────────────────────────┘
                                                         │ engine.setParams(EngineParams)
                                                         ▼
 Local music ──▶ Media3 ExoPlayer ──▶ PcmDspStage ──▶ EngineCore.render() ──▶ AudioTrack 48 kHz stereo
 (Media3 1.9.5)   DspAudioProcessor   resample→48k     tonal→spatial→space→    (PCM float, fallback PCM16)
                                      SMART analysis   stereo→dynamics→limiter
 Demo/test/WAV ─────────────────────┘ (pre-DSP)
 External capture (beta, AudioPlaybackCapture) ────────┘ (copy path, documented limits)
```

No new module, dependency, permission, Activity, WebView or HTML page. DSP graph, Media3
pipeline, EngineCore and the MIX/SMART algorithms are unchanged in design.

## 2. Spatial mode vs automation mode (v0.7.1 P0)

Two independent states live in `EngineHub`:

| State | Field | Meaning |
|---|---|---|
| Base spatial mode | `activeMode: ModeId` | 3D/4D/8D/16D/360, a tonal mode, CUSTOM… chosen by the user |
| Automation | `automation: "NONE" \| "MIX" \| "SMART"` | which engine drives the effective layers |

`core/engine/SpatialSelection.kt` is the pure rule module for spatial selection and automation:

- `select(state, mode)` returns `State(mode, normalizeAutomation(state.automation))`.
  SMART + 3D → SMART + 8D, MIX + 4D → MIX + 16D, NONE + 3D → NONE + 360. Used in production
  by `EngineHub.selectMode` and `EngineHub.setCustomLayers`.
- `cycle(state)` = pure helper for a MODE-button cycle (next spatial mode + `select`), covered
  by tests; the widget MODE button computes the next mode and calls `EngineHub.selectMode`,
  which goes through `select`.
- `startAutomation` / `stopAutomation` = pure helpers that change only the automation field,
  covered by tests; production sets `automation` in its own MIX/SMART start and stop paths.
- `restore(automation, modeName)` = pure restart rule (unknown values → NONE / 3D), covered by
  tests; `EngineHub.loadSettings` validates the saved `automation` with `normalizeAutomation`
  and restores `active_mode` separately.

Call sites: `EngineHub.selectMode` (widget 4×2, overlay chips, Modes screen, Plasma bridge),
`EngineHub.setCustomLayers` (CUSTOM keeps the automation). `applyProfile` and `finishAutoEq` still
switch explicitly to a static mode; they are documented product actions, not quick controls.

Engine consequences:

- `MIX` tick signature uses `"MIX"` instead of `activeMode`, so selecting a spatial mode while
  MIX runs does NOT call `engine.setParams` and does not restart the crossfade. The base mode is
  stored and displayed, and becomes effective when MIX stops.
- `SMART` tick signature depends on the SMART decision, not on `activeMode`; same result.
- `NONE` tick signature uses `activeMode.name`: the engine recompiles once, as expected.
- `saveSettings()` persists `active_mode` and `automation`; the pure restart rule is covered by
  `SpatialSelectionTest.stateRestoredAfterProcessRestartMatchesTheSavedSelection`. JVM tests do
  not instantiate `EngineHub` (Android dependencies): the `loadSettings` → `normalizeAutomation`
  wiring is checked by code reading and compilation, not by an executed test.

UI: the overlay chip highlight and the Modes list "base" badge now follow `activeMode` in every
automation state. The overlay mode line and the 4×2 widget show
`<automation label> · base <spatial mode>` while MIX/SMART is active. The Modes screen
message says that MIX/SMART keeps running.

## 3. Persistence (v0.7.1 P0)

SharedPreferences file `sonic_sphere_prefs` is the single store (no concurrent system).
All writes use `SharedPreferences.Editor.apply()`: the file replacement is atomic; a crash
leaves either the old or the new file, never a partial write.

| Key | Format | Content | Versioning |
|---|---|---|---|
| `active_mode`, `automation` | string | base mode, automation flag | validated with `SpatialSelection` |
| `mix_config` | `sonicsphere.mix` v1 | scenes (names + layers + params), allowed/forbidden types, allowed transitions, `minDwellMs`, `transitionMs`, curve, tempo, intensity range, unpredictability, loop | `formatVersion` 1..`CURRENT_VERSION`; unknown/newer → ignored → defaults |
| `smart_config` | `sonicsphere.smart` v1 | sensitivity, enabled profiles, min confidence, hold, dwell, locked, locked profile, adaptive intensity, history limit | same |
| `automation_state` (new) | `sonicsphere.automation-state` v1 | MIX current scene index, paused, locked | same |
| `custom_layers`, `ab_a`, `ab_b` | `sonicsphere.layers` v1 | user layers | same |
| `profiles_json_v1` | `sonicsphere.profile-store` v1 | user profiles | same |

Decode rules (`ProfileCodec`): payload size limit (200 000 chars), `format` and `formatVersion`
checked, every numeric value clamped to its documented range, unknown effect types dropped,
corrupt JSON or newer version returns `null` and the caller falls back to the defaults
(`MixConfig()`, `SmartConfig()`, `AutomationRuntimeState()`). Older v1 payloads that lack a field
receive the documented default (tested in `AutomationPersistenceTest`).

MIX runtime state:

- `EngineHub.persistMixRuntimeIfChanged(frame)` runs on the control thread inside the MIX tick.
  It stores the stable scene (the target scene while a crossfade runs), `paused` and `locked`,
  and writes only when one of them changes.
- On startup `init()` calls `mix.updateConfig(mixConfig)`, `mix.start(now, scene)`, then
  `mix.pause(now)` / `mix.lock(now)` if they were saved. `startMix()` resumes at the saved scene.
- Restoration restarts the automation configuration only. It never starts audio playback:
  `playing` stays false and `MusicController` is untouched (Android media rules preserved).

SMART runtime state:

- User configuration and activation are persisted as before (`smart_config`, `automation`).
- `lockSmart(true, null)` now resolves the profile currently applied by SMART
  (`smartDecision?.profile ?: smart.current().profile`) and stores it as `lockedProfile`, so a
  restart stays locked on the same profile instead of falling back to 3D.
- The last content decision itself is not restored: it derives from the audio signal, which is
  measured again after restart (`smart.reset()`); the first decision arrives after ~0.5 s of signal.

## 4. DSP graph (unchanged, see docs/DSP_ENGINE.md)

Stages per 256-frame block at 48 kHz: adaptive bass → bass enhancer → 10-band EQ → tone stack →
spatial stage (parallel blend of up to 4 SpatialUnits, ImmersiveUnit, AmbisonicsUnit, dry
remainder) → reverb/Haas → widener/crossfeed → compressor/night/loudness/adaptive → smoothed
master gain → look-ahead limiter (64 samples, ceiling 0.97) → optional loudness-matched A/B →
output. Plan swaps use a 4 ms fade-out / 64-sample hold / 4 ms fade-in.

Threading: `EngineCore.render` never allocates, locks or performs I/O (verified by code audit:
preallocated scratch buffers, no collection creation in the render path, `SpatialUnit`/`ReverbUnit`
use fixed arrays, `computePose` writes to a 3-float scratch). MIX/SMART control computations
(`mix.frame`, `AutomationStack`, signatures) run on the control thread at 20 Hz and are allowed
to allocate.

## 5. Files changed in v0.7.1

- New: `core/engine/SpatialSelection.kt`, `SpatialSelectionTest.kt`, `AutomationPersistenceTest.kt`,
  `DspValidationTest.kt`, `SpatialValidationTest.kt`, the six v0.7.1 docs + release notes.
- Modified: `service/EngineHub.kt` (selectMode, layer signatures, MIX runtime persistence, lockSmart,
  setCustomLayers), `core/profiles/Profiles.kt` (automation runtime state codec),
  `overlay/OverlayService.kt`, `widget/SonicWidgetProvider.kt`, `ui/ModesScreen.kt`,
  `res/values/overlay_widget_strings.xml` (2 strings), `app/build.gradle.kts` (version),
  README, CHANGELOG.
