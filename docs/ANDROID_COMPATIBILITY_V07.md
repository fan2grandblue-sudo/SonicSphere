# Sonic Sphere — Android compatibility v0.7

## Real processing vs capture vs blocked

| Case | Status | Mechanism |
|---|---|---|
| Sonic Sphere's own sources (local files, internal demo/tone, WAV) | Real DSP on the decoded PCM | Media3 → DspAudioProcessor → PcmDspStage → EngineCore |
| Audio from other apps | BLOCKED for universal processing | No public API to attach an effect to another app's session or to the global mix |
| `AudioPlaybackCapture` (opt-in beta) | Copy path, NOT integration | MediaProjection consent; original app keeps playing → two audible streams possible |
| System-wide / root | Not implemented | Out of scope (would need privilege) |

## Musicolet

- Musicolet's audio is not capturable unless the app allows capture (`allowAudioPlaybackCapture`
  or `USAGE` policy). In practice Musicolet sets capture to system/none, so capture usually fails
  or returns silence.
- Even when capture succeeds, the original Musicolet playback continues: Sonic Sphere cannot mute
  or replace it. Double audio / echo / latency is expected. This is NOT considered a successful
  integration.
- Recommended user path: play files through Sonic Sphere's own library (real DSP) instead of
  capturing Musicolet.

## Audio focus / interruptions

- Media3 audio focus handling; pause on focus loss, resume after (verified on v0.5.1.1 emulator).
- `AUDIO_BECOMING_NOISY` (headset unplug) handled by Media3.
- Bluetooth profile auto-switch optional (`btDetect`).

## Permissions

- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`,
  `POST_NOTIFICATIONS`, `WAKE_LOCK`, `RECORD_AUDIO`, `SYSTEM_ALERT_WINDOW`.

## Device/version matrix

- minSdk 29 (Android 10), targetSdk/compileSdk 35 (Android 15).
- x86_64 emulator (Android 15) smoke-tested; no physical device available.

## Dolby Atmos

- Not decoded or certified. "Immersive 360" is an "Atmos-inspired" stereo widening + reflections
  effect. The project does not claim Dolby support. See `docs/SPATIAL_AUDIO.md`.