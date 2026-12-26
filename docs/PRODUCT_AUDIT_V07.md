# Sonic Sphere v0.7.0-alpha01 — Product audit

Date: 26/12/2026 · base `v0.6.0-alpha01` (`e23ed8d`) · branch `v0.7.0-alpha01` ·
versionName `0.7.0-alpha01` · versionCode 9.

## A. Initial state

Repository audited: branches `main`, `v0.5.0..v0.6.0` all present; release `v0.6.0-alpha01`
(id 498695592) intact; CI green on `e23ed8d`; no open PRs. Audit doc `docs/PRODUCT_AUDIT_V06.md`
read in full. Core architecture (DSP graph, 48 kHz AudioTrack, Media3 1.9.5, EngineCore, effects,
MIX scenes, layers, HTML interface, bridge) preserved.

## B. Developments

- Persisted automation mode (NONE/MIX/SMART) across restarts + engine restart in `init()`.
- Widget (4×2): spatial mode cycle button + intensity +/− buttons; new actions wired.
- Overlay: row of 5 spatial mode chips with active highlight.
- Pure `QuickControls` helper + `QuickControlsTest` (3 tests).
- Version bump 0.7.0-alpha01 / 9.
- Docs: this file, `ARCHITECTURE_V07.md`, `AUDIO_ENGINE_V07.md`, `SMART_ENGINE_V07.md`,
  `MIX_ENGINE_V07.md`, `ANDROID_COMPATIBILITY_V07.md`, `TEST_REPORT_V07.md`, release notes,
  README/CHANGELOG updates.

## C. Audio engine

Unchanged core: file → decoder → PCM → DSP → output verified (JVM + emulator). Spatial modes
3D/4D/8D/16D/360 are real, measurable stereo binaural approximations (not multichannel, not Dolby).
Effects stack with order/conflicts/limits. MIX and SMART distinct and operational. External audio
from other apps BLOCKED (AudioPlaybackCapture is a beta copy path with double-playback risk).

## D. Android

- Widget: compact (2×1) play/bypass; expanded (4×2) play/bypass/MIX/SMART/mode-cycle/intensity
  +/-/favourites. Refreshes on state change.
- Overlay: draggable, collapse/expand, intensity slider, bypass/play/MIX/SMART, mode chips,
  favourites, hide 60 s, permission-loss handling.
- Permissions unchanged.

## E. Tests

See `docs/TEST_REPORT_V07.md`: 262 tests, 0 failures; lint 0 errors; builds OK; emulator smoke OK.

## F. GitHub

Branch `v0.7.0-alpha01` created from `e23ed8d`; commits to be pushed; CI to be re-run;
release `v0.7.0-alpha01` to be created with signed APK + SHA-256.

## G. Limits

- No listening test / no physical device.
- Spatial modes are stereo binaural approximations; head tracking is sensor approximation.
- System-wide processing impossible (public API).
- MIX has no control on the seven HTML pages (owner-managed).
- SMART/MIX decisions not persisted (only the automation flag).
- Overlay/widget mode cycling restarts the mode (automation reset to NONE), which stops MIX/SMART.

## H. Scores (0–5)

- Architecture: 4.5
- Code quality: 4.0
- Audio engine: 4.0
- Spatialisation: 3.5
- MIX: 4.0
- SMART: 4.0
- Interface: 4.0
- Android compatibility: 3.5
- Stability: 4.0
- Overall maturity: 4.0

## Comparison v0.6 → v0.7

v0.6 closed the P0/P1 product defects (A/B bypass in automation, quick tones, end-of-queue play,
empty-library entry, settings routing, widget status). v0.7 adds persistence of the automation
choice, real quick controls on the widget (mode cycle, intensity +/-) and mode selection on the
overlay, plus a pure testable `QuickControls` helper and the full v0.7 documentation set. The
DSP core, spatial model and MIX/SMART engines are unchanged in design; only their lifecycle
(persistence) and surface controls improved. Audible quality and hardware validation remain the
main outstanding work.