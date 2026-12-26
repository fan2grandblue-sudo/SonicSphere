# Sonic Sphere — Audio engine v0.7

## Signal path

Local music: Media3 ExoPlayer decodes → `DspAudioProcessor` → `PcmDspStage` (sinc resampler to
48 kHz) → `EngineCore` → AudioTrack (48 kHz, stereo, PCM 16). Legacy internal sources (demo synth,
test tone, WAV, external capture) feed `EngineCore` directly. All sources share one DSP graph.

## EngineCore

- Sample rate 48 000 Hz, 2 channels, 256-frame blocks.
- Allocation-free render path; plan crossfade 4 ms; 64-frame A/B alignment.
- Look-ahead limiter (ceiling 0.97 default, release 140 ms).
- Bypass path is bit-exact (verified by `DspProofTest`, `AutomationStackTest`).

## Spatial modes (measurable characteristics)

| Mode | Technique | Motion (balance variance) | Side/mid | Notes |
|---|---|---|---|---|
| 3D Spatial | HRTF-lite panning (ITD/ILD, head shadow, air absorption, distance) | low | keeps stereo side | centred source stays stereo via `stereoKeep` |
| 4D Motion | 3D + OrbitTrajectory (speed, radius, depth, elevation, wobble) | medium | — | orbit around listener |
| 8D Orbit | faster/deeper orbit + reverb + stereo widening | high | widened | multi-layer |
| 16D Multilayer | several independent orbit layers summed | high (differs from 8D) | — | `meanAbsDiff` > 0.01 or variance diff > 10 % |
| Immersive 360 | bass centred, mid/high widened, early reflections (12/21 ms) | — | side/mid ×1.10 vs 3D | "Atmos-inspired"; not Dolby decoding |

Verification: `ModeDistinctnessTest` (8 tests) renders every mode offline and asserts measurable
differences. Dolby Atmos is NOT decoded; the project does not claim Dolby certification.

## Effects stacking

- Layers compose in `EngineCore` in `order` sequence.
- Conflicts detected by `ConflictDetector` (reported in state, not auto-removed).
- `EffectSpecs.sanitize` clamps params per type.
- Limits: layer count bounded by the mode catalogue and `MAX_SCENES` (MIX); CPU budget measured
  (JVM: 0.14 % bypass … 3.20 % 16D+ of one core).
- A/B comparison (processed vs original) works in every automation mode since v0.6.0.

## MIX engine

See `docs/MIX_ENGINE_V07.md`.

## SMART engine

See `docs/SMART_ENGINE_V07.md`.

## External capture (beta)

`AudioPlaybackCapture` via MediaProjection consent. The original app keeps playing, so this is a
COPY path, not an integration: two audible streams may result. See
`docs/ANDROID_COMPATIBILITY_V07.md`.