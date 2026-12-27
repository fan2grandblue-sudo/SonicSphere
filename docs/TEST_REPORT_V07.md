# Sonic Sphere — Test report v0.7

## Automated (JVM)

Command: `./gradlew --no-daemon :app:testDebugUnitTest`

- **262 tests, 0 failures, 0 errors, 0 skipped, 30 suites.**
- New vs v0.6.0: `QuickControlsTest` (3).
- Suites unchanged otherwise: `AutomationStackTest` (6), `MusicSnapshotTest` (6),
  `SmartEngineTest` (16), `MixEngineTest` (22), `ModeDistinctnessTest` (8), `SpatialTest` (7),
  `DspProofTest` (8), `RealMusicDspTest` (9), etc.
- Lint: `:app:lintDebug` → **0 errors, 14 warnings, 5 informations** (unchanged rule families).

## Build

- `:app:assembleDebug` and `:app:assembleRelease`: BUILD SUCCESSFUL.
- Release APK: 27.3 MB range, signed (v2), non-debuggable, zipalign OK, versionCode 9.

## Emulator

- Android 15 (x86_64, `-no-audio`), release APK installed over the previous build:
  launch OK, pid alive, no crash/ANR in logcat during the first session.
- Full feature re-run (import, playback, widget, overlay) NOT performed in this session;
  v0.6.0 results stand for the unchanged code paths.

## Not tested / blocked

- Listening tests (no audio output on emulator, no headphones).
- Physical device (Pixel 6a or other): CPU/latency/battery/thermal, Bluetooth, real calls,
  lock screen, overlay permission flow, widget 2×1 on a retail launcher.
- `AudioPlaybackCapture` with real third-party sources.
- Head-tracking with real sensors.