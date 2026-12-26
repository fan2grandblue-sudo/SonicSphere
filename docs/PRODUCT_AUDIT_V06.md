# Sonic Sphere v0.6.0-alpha01 — Product completion audit and report

Date: 26/12/2026 · baseline `v0.5.1.1-alpha01` (`42e66a5395196bd56639d670c9525494da19a6af`) ·
branch `v0.6.0-alpha01` · versionName `0.6.0-alpha01` · versionCode 8 · package `com.sonicsphere` ·
Android 10–15 (API 29–35).

Status words used everywhere in this document:

- **VERIFIED** — tested and confirmed by the stated method (JVM test, emulator observation, or
  download/hash check).
- **PARTIALLY VERIFIED** — some aspects tested, others pending.
- **NOT VERIFIED** — not tested.
- **BLOCKED** — not possible with the public Android API or without hardware.

**No physical device, headphones or Bluetooth accessory was available.** All emulator runs use
`-no-audio` (no audible output). No listening test was made. Every claim below is limited to what
was actually observed.

---

## 1. Complete product gap analysis (source audit)

The baseline source was re-read (not the earlier reports). Each advertised feature was checked for:
implementation, connection to the audio engine, processing of decoded PCM, behaviour during
playback, quality/stability, persistence, tests and limits.

| Feature | Baseline classification | Evidence in source | After v0.6.0 | Status after v0.6.0 |
|---|---|---|---|---|
| File → decoder → PCM → DSP → output | VERIFIED | Media3 1.9.5 `ExoPlayer` → `DspAudioProcessor` → `PcmDspStage` (sinc resampler) → `EngineCore` → 48 kHz stereo PCM16; JVM tests on 7 real CC0 tracks; emulator shows `PCM 16 bits` | Unchanged | VERIFIED (JVM + emulator, no listening) |
| 3D / 4D / 8D / 16D / 360° modes | PARTIALLY IMPLEMENTED (honest, real DSP) | Real binaural/stereo layers in `EngineCore` (ITD/ILD pan, orbit motion, multilayer, room/HRTF-lite); stereo output only. JVM `DspProofTest` confirms the output changes; not a multichannel system | Unchanged | PARTIALLY VERIFIED (DSP numerically verified, audible result NOT VERIFIED) |
| Headroom, limiter, loudness, phase | VERIFIED (numerical) | Look-ahead limiter, per-layer mix, bypass path bit-exact, A/B 64-frame alignment, 4 ms plan crossfade; peak ≤ 1.0 in tests | Unchanged | VERIFIED (JVM numerical) |
| SMART analysis of real PCM | PARTIALLY IMPLEMENTED | `SignalAnalyzer` on pre-DSP PCM (10-band spectrum, flux, tempo via phase coherence, silence/clip); dwell 4.5 s + hold 1.2 s + anti-oscillation; JVM tests | **Fixed:** analyzer reset is now audio-thread safe and no longer wipes the SMART decision from the audio thread on seek/track change | VERIFIED (JVM) / PARTIALLY VERIFIED (emulator) |
| SMART adaptation applied to audio | **PLACEHOLDER-like defect (P0)** | EngineHub `compileParams(...)` was called with bypass `false` and `stateBypass = false` hard-coded for SMART and MIX: the A/B switch did nothing while SMART or MIX was active. Confirmed live on baseline: Studio pill stayed `B · TRAITÉ`. Home quick tone layers (Bass/Clarity/Space) were also dropped in SMART/MIX | **Fixed:** `AutomationStack` builds the plan for every path; bypass, quick layers, frozen motion and intensity scaling are carried into `EngineCore`; `stateBypass = plan.bypass` | VERIFIED (JVM plan + engine tests, emulator: `B · TRAITÉ` ⇄ `A · ORIGINAL` under SMART) |
| SMART truthfulness in the UI | PARTIALLY IMPLEMENTED | `buildPlasmaStateJson` sent the static mode as `mode` and the stored profile as `presetLabel` while SMART was driving the DSP (home showed the stopped mode's name) | **Fixed:** effective title = `SMART · <decision profile>` / `MIX · <scene>`, preset = `SMART` / `MIX` | VERIFIED (emulator: `SMART · Dialogue / Podcast`) |
| MIX processing | PARTIALLY IMPLEMENTED | Real scenes and rules in `MixEngine`; same bypass/quick-layer defect as SMART; MIX is only reachable from the tools drawer (`MixScreen`) or the 4×2 widget, no HTML control exists | **Fixed** with `AutomationStack.mixPlan` and a layer-signature guard; MIX has no control on the seven HTML pages (owner-managed; see §9) | VERIFIED (JVM) / NOT VERIFIED as an end-to-end MIX run on the release build |
| Home quick tone layers (Bass / Clarity / Space) | PARTIALLY IMPLEMENTED | Applied in static mode only (dropped in SMART/MIX) | **Fixed:** appended by `AutomationStack.withQuickLayers` in static, MIX and SMART | VERIFIED (JVM; emulator quick values applied with SMART on) |
| Studio (10-band EQ, Bass Engine, Clarity, Widener, Warmth, A/B) | VERIFIED | `StudioState.toLayers()`, real layers, auto-saved session | A/B under automation fixed (above) | VERIFIED (JVM + emulator) |
| Audio profiles / presets | VERIFIED | 10 audio profiles + 29 modes + saved custom profiles | Unchanged | VERIFIED (JVM + emulator) |
| A/B comparison (processed vs original) | PARTIALLY IMPLEMENTED | A = decoded PCM delayed 64 frames (bit-exact), loudness-matched mode, 4 ms crossfade; broken under SMART/MIX | **Fixed** under every automation mode | VERIFIED (JVM + emulator) |
| Local music player: import, library, metadata | VERIFIED | SAF without copying, persistable URI permission, `MusicLibrary` JSON, metadata reader | Unchanged | VERIFIED (emulator: 9 tracks, 2 rejected with message) |
| Persistent library, queue, position | VERIFIED | `PlaybackQueue.SavedSession` in SharedPreferences | Unchanged | VERIFIED (emulator: force-stop → relaunch restores track, position, queue, quick tone) |
| Missing / deleted / corrupt files | VERIFIED | `PlaybackErrorPolicy` skips failing items without loop | Unchanged | VERIFIED (emulator: deleted track → skipped) |
| Seek, pause, resume | VERIFIED | Media3 seek + `PcmDspStage` flush | Unchanged | VERIFIED (emulator, previous run) |
| Shuffle, repeat, queue | PARTIALLY IMPLEMENTED | Real queue rebuild on shuffle; **after a queue reached its natural end the stale `playWhenReady=true` (kept by Media3 at `STATE_ENDED`) made Play call `pause()`**: the widget `Lecture` button and the mini-player Play did nothing on the first press | **Fixed:** `MusicSnapshot.isActive` (playing, or playWhenReady and not ended); Play after the end restarts the queue from its first item; `togglePlay`, `musicPlayPause`, `togglePlayPause` and `musicPreparing` updated | VERIFIED (JVM `MusicSnapshotTest`; emulator re-check after rebuild) |
| Background playback, notification, MediaSession | VERIFIED | `MusicService` (`MediaSessionService`) + Media3 default notification | Unchanged | VERIFIED (emulator: Home key → PLAYING, `media_session dispatch pause/play`, notification media card) |
| Audio focus / interruptions | VERIFIED | Media3 audio focus handling; simulated call on baseline | Unchanged | PARTIALLY VERIFIED (emulator call simulation on v0.5.1.1; not repeated on v0.6.0) |
| Headset / Bluetooth events | PARTIALLY IMPLEMENTED | Media3 `becoming noisy` + Bluetooth profile option | Unchanged | NOT VERIFIED (no hardware) |
| First launch / empty library | **PLACEHOLDER-like defect (P1)** | The injected music bar was hidden (`display:none`) when no track existed, so a fresh install had no visible entry point to import music (only the undocumented long-press on the logo) | **Fixed:** the bar is always shown on `home.html`; empty state reads "Importer de la musique — Appuyer pour importer", tapping opens the music sheet | VERIFIED (emulator fresh install, release APK) |
| Settings header button on Modes / Studio / Presets / Visualizer | **PLACEHOLDER (dead control)** | These four HTML pages contain `<button aria-label="Settings">` with no action; tapping it did nothing | **Fixed without editing the HTML:** `bridge.js` intercepts the click and calls `SonicBridge.nav('settings.html')` | VERIFIED (emulator: Modes and Studio → Paramètres) |
| Presets / Visualizer pages | VERIFIED | Real preset cards; visualizer styles | Unchanged | PARTIALLY VERIFIED (settings routing checked on Modes and Studio) |
| Widgets (2×1 and 4×2) | PARTIALLY IMPLEMENTED | Real `RemoteViews`, actions call `EngineHub`; wide widget described a demo source in its status | **Improved:** while local music plays, status shows `En lecture · <title>` in `overlay_widget_strings.xml`; play button now restarts a finished queue (via `isActive`) | PARTIALLY VERIFIED (emulator: 4×2 placed on launcher, buttons broadcast delivered; play-after-end fixed and re-checked; 2×1 NOT VERIFIED on launcher) |
| Floating overlay | VERIFIED on v0.3 | `OverlayService`, actions call the hub | Unchanged | NOT RE-TESTED on v0.6.0 (previous emulator validation stands) |
| In-app audio capture (`AudioPlaybackCapture`) | PARTIALLY IMPLEMENTED (beta) | `ExternalCapture` with MediaProjection consent | Unchanged | NOT VERIFIED in v0.6.0 |
| Processing audio from other apps / system-wide | BLOCKED (public API) | `AudioEffect` on a third-party session needs a session id that is not exposed; no global effect without root/privilege | Unchanged, documented honestly | BLOCKED |
| Head tracking (phone sensors) | PARTIALLY IMPLEMENTED (approximation) | Rotation-vector approximation, recentring, stops when paused | Unchanged | VERIFIED on v0.3 emulator; not re-run |
| Head tracking native / camera | MISSING, shown as unavailable | `EngineHub` message "non implémenté dans cette version"; never opened | Unchanged | BLOCKED (no supported API/device in this project) |
| Tutorial at first launch | PARTIALLY IMPLEMENTED | `tutorialSeen` dialog exists only in the legacy Compose root; the Plasma root starts on `home.html` | Not changed; first-launch guidance is now the visible import bar (§9 manual HTML note) | PARTIAL |
| Languages / light theme | PARTIALLY IMPLEMENTED | Language translates only the Settings page; `theme-light` exists only in `settings.html` | Not changed (HTML owner) | PARTIAL (owner HTML) |
| Audio engine quality of service | VERIFIED (JVM) | Allocation-free audio path, plan crossfade, limiter; JVM throughput 0.14 % (bypass) to 3.20 % (16D+) of one core | Unchanged | VERIFIED (JVM) / NOT VERIFIED on a physical CPU |

### Prioritised gap analysis (as found at baseline)

| Priority | Gap | Type | State in v0.6.0 |
|---|---|---|---|
| P0 | A/B bypass ignored in MIX and SMART (button changed appearance only) | Defect | **Fixed** |
| P0 | Home Bass / Clarity / Space layers ignored in MIX and SMART | Defect | **Fixed** |
| P0 | SMART decision state mutated from the audio thread on seek / track change (`smart.reset()` in `PcmDspStage`) | Stability defect | **Fixed** |
| P0 | UI showed the static mode / stored profile instead of the profile SMART was really applying | Truthfulness | **Fixed** |
| P1 | Fresh install: no visible way to import music (bar hidden while library empty, tutorial absent in Plasma root) | Product blocker | **Fixed** (bar always visible) |
| P1 | Dead Settings button on 4 HTML pages | Dead control | **Fixed** in `bridge.js` (no HTML edit) |
| P1 | After a queue ended, Play (widget / mini-player) called pause instead of restarting | Playback reliability | **Fixed** (`MusicSnapshot.isActive`) |
| P1 | Widget status showed "démo" wording while a real track was playing | Truthfulness | **Fixed** |
| P1 | `mode`/`presetLabel` persisted mismatch for SMART/MIX | Truthfulness | **Fixed** |
| P2 | MIX has no control on the HTML pages | Interface gap (owner HTML) | Reported, not added (no HTML edits allowed) |
| P2 | Settings header button missing on the 4 pages | Interface gap (owner HTML) | Worked around in `bridge.js`; HTML change recommended |
| P2 | Language / light theme limited to `settings.html` | Interface gap (owner HTML) | Reported only |
| P2 | Notification artwork URI (`file://` in private storage) not readable by SystemUI | Cosmetic | Reported only |
| — | System-wide audio processing, native head tracking, camera tracking | BLOCKED | Documented as unavailable |

---

## 2. Prioritised implementation plan

| Milestone | Priority | Content | State |
|---|---|---|---|
| M1 — Core correctness | P0 | `AutomationStack` (pure plan builder), EngineHub MIX/SMART/bypass/quick-layer fixes, audio-thread-safe SMART reset, truthful mode/preset label, JVM tests (`AutomationStackTest`, `SmartEngineTest` additions) | Done |
| M2 — Product completeness | P1 | Always-visible music bar with empty-state import call-to-action, settings routing on the 4 pages via `bridge.js`, end-of-queue Play fix (+ `MusicSnapshotTest`), widget status with real track title, version bump 0.6.0-alpha01 / 8 | Done |
| M3 — Validation | P0/P1 | Full JVM suite, lint, debug + release builds, APK checks, emulator: fresh install, upgrade from v0.5.1.1, import, playback, background, persistence, widget, 0 crash / 0 ANR | Done (see §6) |
| M4 — Release & docs | P1 | This audit, release notes, README, CHANGELOG, targeted doc updates, commit, pre-release `v0.6.0-alpha01` with signed APK + SHA-256, previous releases untouched | Done; publication verified (§11) |
| Not started | P2 | Overlay / routing / advanced spatial work — P0 and P1 gaps above were cleared first; the remaining P2 gaps are HTML-owner items or BLOCKED by Android | Deferred by design |

No P2 feature work was started while P0 items were open. P2 items already present (widgets, overlay)
were left functionally unchanged except the two truthfulness/reliability fixes listed.

---

## 3. Open-source projects evaluated and licences

No new third-party dependency was added in v0.6.0. The evaluation from v0.5 (GitHub statistics
collected 26/12/2026 via `api.github.com`) was reused; Media3 is the only adopted component.

| Project | URL | Licence (SPDX) | Decision | Reason |
|---|---|---|---|---|
| AndroidX Media3 (ExoPlayer, Session) | https://github.com/androidx/media | **Apache-2.0** | **Adopted** (already at 1.9.5 since v0.5.1.1; unchanged) | Official Android media library: platform decoders, `AudioSink` with custom `AudioProcessor`, `MediaSession`, `MediaSessionService`, notification, audio focus. Used for decode/transport only; all DSP is original `com.sonicsphere.core` code. |
| ExoPlayer (legacy repo) | https://github.com/google/ExoPlayer | Apache-2.0 | Not used | Deprecated in favour of `androidx/media`. |
| RetroMusicPlayer | https://github.com/RetroMusicPlayer/RetroMusicPlayer | GPL-3.0 | Study only | Strong copyleft, incompatible with this Apache-2.0 code base; no reusable DSP. |
| Fossify Music Player | https://github.com/FossifyOrg/Music-Player | GPL-3.0 | Study only | Same. |
| OuterTune | https://github.com/OuterTune/OuterTune | GPL-3.0 | Study only | Same. |
| InnerTune | https://github.com/z-huang/InnerTune | GPL-3.0 | Study only | Same. |
| SimpMusic | https://github.com/maxrave-dev/SimpMusic | GPL-3.0 | Study only | Same. |
| RiMusic | https://github.com/fast4x/RiMusic | GPL-3.0 | Study only | Same. |
| Eigentone | https://github.com/Dragjon/eigentone | GPL-3.0 | Study only | Strong copyleft; shell-access workaround not reused. |
| fxdsp | https://github.com/kdrag0n/fxdsp | MIT | Not integrated | Inactive; no spatialisation; existing biquad filters suffice. |
| MWEngine | https://github.com/igorski/MWEngine | MIT | Not integrated | Oversized (NDK/SWIG/CMake) for one playback stream; DSP is already allocation-free. |
| Oboe | https://github.com/google/oboe | Apache-2.0 | Candidate only | Low-latency native I/O; `AudioTrack` through Media3 already handles output. Reconsider only if measured latency on a physical phone is insufficient. |
| TarsosDSP | https://github.com/JorenSix/TarsosDSP | GPL-3.0 | Excluded | GPL; FFT/flux/onsets/tempo already implemented and tested on real music. |
| SpeexDSP / libsamplerate | https://github.com/xiph/speexdsp · https://github.com/libsndfile/libsamplerate | BSD-3 / BSD-2 | Not integrated | Resampling is done by the tested 48-tap `SincResampler`. |

Already vendored assets are unchanged: Tailwind Play CDN script (MIT), fonts (OFL 1.1), Material
Symbols (Apache-2.0). Details: `docs/OPEN_SOURCE_RESEARCH_V05.md`, `docs/OPEN_SOURCE_RESEARCH_V04.md`,
`docs/MEDIA3_OSS_AUDIT_V051.md`, `NOTICE`.

---

## 4. Features actually implemented or fixed in v0.6.0-alpha01

1. **A/B bypass honoured in MIX and SMART** — the engine now receives the real bypass flag in every
   automation mode (`AutomationStack.Plan`, `compileParams(plan.engineLayers, plan.bypass, …)`,
   `stateBypass = plan.bypass`).
2. **Quick tone layers (Bass / Clarity / Space) active in MIX and SMART** — appended by
   `AutomationStack.withQuickLayers`, scaled with SMART's decision intensity like every other layer.
3. **Stable SMART automation** — the audio thread no longer calls the full `SmartEngine.reset()`;
   `resetAnalysis()` only requests a buffer reset (`@Volatile resetRequested`, executed at the start
   of `analyze()`), so the decision, candidate profile and history stay owned by the control thread.
   `PcmDspStage.configure()/reset()` use it (seek, track change, sample-rate change).
4. **Truthful automation labels** — while SMART is active the Plasma title shows
   `SMART · <profile actually applied>`; MIX shows `MIX · <scene>`; preset label shows `SMART` or `MIX`.
5. **MIX plan guard** — MIX rebuilds the engine plan only when its layer signature changes
   (`lastMixSig`), and clears it on start/stop.
6. **Main Play routes to the last chosen source** — `requestPlay()` uses `musicPreferred`: local
   music resumes after playing music; the internal demo generator still starts on a fresh install.
7. **Visible music entry on first launch** — the home music bar is always shown; an empty library
   shows "Importer de la musique / Appuyer pour importer" instead of hiding the bar.
8. **Settings button on Modes, Studio, Presets and Visualizer** now opens `settings.html`
   (interception in `bridge.js`, HTML files untouched).
9. **End-of-queue Play fix** — after a queue finished naturally, Play (widget, mini-player, legacy
   button) restarts the queue from its first item instead of calling pause; `musicPreparing` is
   false at the end.
10. **Widget status with the real track** — `En lecture · <title>` while local music plays, with a
    "Musique locale" fallback.
11. **Version** — `versionCode` 8, `versionName` `0.6.0-alpha01`.

Not changed (deliberately): the seven HTML pages, the activity/window structure, the DSP
coefficient design, the Media3 version, dependencies, permissions, and the public UI layout.

---

## 5. Files and architecture modified

### Architecture (unchanged shape)

`home/modes/studio/presets/visualizer/settings/widget.html` (verbatim assets + `bridge.js`) ↔
`PlasmaBridge` ↔ `PlasmaControl` ↔ **`EngineHub`** (control thread) ↔ **`EngineCore`** (DSP) and
**`MusicController`** → `MusicService` (`MediaSessionService`) → `DspAudioProcessor` →
`PcmDspStage` → `EngineCore`. New in this version: **`AutomationStack`** (pure Kotlin) sits between
`EngineHub` and `EngineCore` for every automation path.

### Files

| File | Change |
|---|---|
| `app/src/main/java/com/sonicsphere/core/engine/AutomationStack.kt` | **New.** Pure plan builder: `Plan(layers, bypass, label, engineLayers)`, `withQuickLayers`, `freezeMotion`, `scaleForIntensity`, `mixPlan`, `smartPlan`. |
| `app/src/main/java/com/sonicsphere/service/EngineHub.kt` | MIX/SMART use `AutomationStack`; bypass passed to `compileParams`/`stateBypass`; `lastMixSig` guard; `requestPlay()` uses `musicPreferred`; `togglePlay`/`musicPlayPause` use `MusicSnapshot.isActive`; `musicPreparing` excludes `ended`; `withQuickLayers` delegates to `AutomationStack`. |
| `app/src/main/java/com/sonicsphere/core/smart/SmartEngine.kt` | `SignalAnalyzer.reset()` now thread-safe (volatile flag + invalidate published snapshot), `resetBuffers()` on the audio thread, `SmartEngine.resetAnalysis()`. |
| `app/src/main/java/com/sonicsphere/core/music/PcmDspStage.kt` | `configure()`/`reset()` call `smart.resetAnalysis()`. |
| `app/src/main/java/com/sonicsphere/music/MusicController.kt` | `MusicSnapshot.isActive`; `play()` restarts the queue from index 0 after `STATE_ENDED`; `togglePlayPause()` uses the same rule. |
| `app/src/main/java/com/sonicsphere/ui/PlasmaScreen.kt` | Effective `mode` / `presetLabel` in `buildPlasmaStateJson` for SMART and MIX. |
| `app/src/main/assets/plasma/bridge.js` | Always-visible music bar with empty state; settings-button routing for the 4 pages. (`node --check` passed.) |
| `app/src/main/java/com/sonicsphere/widget/SonicWidgetProvider.kt` | Widget status uses the local music title while music plays. |
| `app/src/main/res/values/overlay_widget_strings.xml` | New strings `ow_widget_status_playing_music`, `ow_widget_music_fallback`. |
| `app/build.gradle.kts` | `versionCode` 7 → 8, `versionName` → `0.6.0-alpha01`. |
| `app/src/test/java/com/sonicsphere/core/engine/AutomationStackTest.kt` | **New.** 6 tests. |
| `app/src/test/java/com/sonicsphere/music/MusicSnapshotTest.kt` | **New.** 6 tests. |
| `app/src/test/java/com/sonicsphere/core/smart/SmartEngineTest.kt` | +2 tests (audio-thread reset keeps decision; concurrent analyze/reset never throws). |
| `docs/PRODUCT_AUDIT_V06.md`, `docs/releases/v0.6.0-alpha01.md` | **New.** This report and release notes. |
| `README.md`, `CHANGELOG.md`, `docs/FEATURE_AUDIT.md`, `docs/SESSION_HANDOFF.md`, `docs/MUSIC_PLAYER.md`, `docs/TESTING.md` | Updated (version, download link, hash, new sections at the top of each affected document). |

No HTML page was modified; no Activity, WebView or window was added; no permission or dependency
changed.

---

## 6. Exact test results and validation

### 6.1 Build and static checks (final build of this version)

Command: `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`

- **JVM tests: 259 tests, 0 failures, 0 errors, 0 skipped, 29 suites** (`app/build/test-results/testDebugUnitTest`).
  - Baseline: 245 tests / 27 suites. New: `AutomationStackTest` (6), `MusicSnapshotTest` (6),
    `SmartEngineTest` (+2).
  - `AutomationStackTest` covers: bypass carried by MIX and SMART plans; quick layers present and
    scaled in MIX/SMART; clamping of bad input; frozen motion zeroes orbit speed/rhythm and keeps
    other layers; bypassed plans produce bit-exact output through `EngineCore`; a processed SMART
    plan changes the real output and keeps peak ≤ 1.0.
  - `SmartEngineTest` additions: reset requested on the audio thread keeps the current decision and
    marks metrics invalid; concurrent `analyze()` and reset requests never throw.
  - `MusicSnapshotTest`: `isActive` for playing, preparing/buffering, paused, ended with stale
    `playWhenReady`, ended and paused, disconnected.
- **Lint: 0 errors, 14 warnings, 5 informations** (same rule families as the baseline:
  `GradleDependency` 6, `AutoboxingStateCreation` 5, `UnusedAttribute` 4, `SmallSp` 2,
  `ExportedService` 1, `DataExtractionRules` 1; informations: `GradleDependency`).
- **APK Release (signed):** `app/build/outputs/apk/release/app-release.apk` —
  **27 339 117 bytes**, SHA-256 `f285900bb85a58d3ea1a3384513462e7bc1f0ad424d18a65f7bb1a62ad2ec5c3`, `versionCode=8`, `versionName=0.6.0-alpha01`,
  v2 signature verified (`apksigner verify`), `zipalign -c 4` OK, non-debuggable.
- **APK Debug:** `app/build/outputs/apk/debug/app-debug.apk` built successfully.

### 6.2 Emulator verification (Android 15 / API 35, x86_64, `-no-audio`, release APK unless stated)

Fresh install of the signed release APK (versionCode 8, `0.6.0-alpha01`) after `adb uninstall`:

| Check | Observed | Status |
|---|---|---|
| First launch | Home page loads: `48 KHZ · STANDBY`, `3D Spatial`, orb `ON`, **music bar visible: "Importer de la musique / Appuyer pour importer"**, progress hidden | VERIFIED |
| Empty library | Music sheet: "Aucun morceau importé · DSP : —", `+ Importer`, guidance text | VERIFIED |
| Import through SAF | Picker opens from `+ Importer`; selected 10 files in `Download/SonicTest` → "9 morceaux importés · 2 ignorés : Format non pris en charge ou fichier corrompu : 09_Corrupt.mp3 ; Fichier vide…"; library lists 9 tracks with real titles/artists/albums/durations and cover art | VERIFIED |
| First playback | Tap a track → sheet closes, MediaSession `PLAYING(3)`, metadata "Acoustic Sketch, SonicSphere Test Lab, CC0 Validation Set"; sheet shows `DSP : 44100 Hz · 2 canaux · PCM 16 bits`; auto-advance 1/9 → 2/9 → 3/9 | VERIFIED |
| Notification permission | Android 13+ dialog "Allow Sonic Sphere to send you notifications?" shown when the first foreground playback starts; allowed | VERIFIED |
| Repeat | `Répét. : non → fichier → morceau` (2 taps) | VERIFIED |
| Shuffle | `Aléa : oui`, queue rebuilt, track index changed (6/9 → 1/9), playback resumed after a short re-buffer (MediaSession `PLAYING` at 0:12) | VERIFIED |
| Modes during playback | 8D → "8D Orbit", 128 BPM, `LIVE`, `BEAT SYNC`; 360 → "Immersive 360 (Atmos-inspired)", `LIVE`, preset updated; MediaSession stayed `PLAYING` | VERIFIED |
| SMART | SMART card → title `SMART · Dialogue / Podcast`, preset `SMART`, `SMART AI Adapting`, `LIVE`; MediaSession `PLAYING` | VERIFIED |
| A/B under SMART | Studio pill `B · TRAITÉ` (`48 KHZ · LIVE`) → tap → `A · ORIGINAL` (`48 KHZ · BYPASS`) → tap → back to `B · TRAITÉ` — the P0 bug is fixed | VERIFIED |
| Settings header button | Studio → Paramètres (tap on the header icon) ; Modes → Paramètres | VERIFIED |
| Home quick tones under SMART (debug build, same code) | BASS tapped → `LOW END +2.0 dB`; SPACE twice → `SPACE 20%`; title stays `SMART · …`, `LIVE` | VERIFIED |
| Background playback | Home key → MediaSession `PLAYING`, position 96.7 s → 111.9 s while backgrounded | VERIFIED (debug build; same code) |
| MediaSession controls | `cmd media_session dispatch pause` → `PAUSED(2)` at 114.8 s; `dispatch play` → `PLAYING(3)`; notification record `pkg=com.sonicsphere … channel=sonic_music … actions=3`; notification media card shows title, artist, prev/pause/next and seek bar | VERIFIED |
| Restart persistence | `am force-stop` → relaunch: bar shows restored track `SonicSphere V…` at `1:36 / 3:30`, paused; library and quick tone (`LOW END +2.0 dB`, `SPACE 20%`) restored; tapping the orb (OFF → ON) resumed **local music** from the saved position (MediaSession `PLAYING`, "SonicSphere Validation Medley (CC0)" at 96.75 s), not the demo synth | VERIFIED (debug build; same code) |
| Deleted file | `05_Bass_Heavy.mp3` removed → tapping "Bass Heavy" skipped it and playback continued (no crash); file pushed back afterwards | VERIFIED (debug build) |
| Queue end + Play fix | Before the fix: queue played to the end (`STOPPED` at last item, Media3 keeps `playWhenReady=true`), widget `Lecture` broadcast `WIDGET_TOGGLE_PLAY` was delivered and produced only `STOPPED` (pause). **After the fix: after the queue ended on its last track (`STOPPED(1)` at 6.0 s, "Wide Stereo"), one tap on the mini-player Play restarted playback from item 1/9 "Acoustic Sketch" (`PLAYING(3)` at 3.8 s); the same was verified with the 4×2 widget `Lecture` button after "Wide Stereo" ended (`PLAYING(3)` at 0:00, active item 0 "Acoustic Sketch")** | VERIFIED (release build) |
| Widget 4×2 | Placed on the launcher via the widget picker: shows "Sonic Sphere", real status, `Mode : SMART · 4D Motion`, buttons `Lecture`, `Bypass`, `MIX`, `SMART ✓`, intensity bar, favourites placeholder; broadcasts delivered. While local music played in the background the widget showed **`En lecture · Electronic Pulse`** then **`En lecture · Orchestral Wave`** (new status string) with an active `Pause` button; widget `Pause` → `PAUSED(2)` at 7.8 s, widget `Lecture` → `PLAYING(3)` resumed; after the queue ended, widget `Lecture` restarted it at item 0. A refresh may lag ~1 s behind a cold restart while the service reconnects (transient "En pause" display, then correct). | VERIFIED (placement, rendering, broadcasts, play/pause/resume, status, restart after end) |
| Widget 2×1 | Listed in the widget picker ("2 × 1 Contrôles rapides Sonic Sphere"); not placed on the launcher | NOT VERIFIED on launcher |
| Upgrade from v0.5.1.1-alpha01 | v0.5.1.1 (versionCode 7) installed, launched, then v0.6.0-alpha01 (versionCode 8) installed with `adb install -r` → `Success`, same `firstInstallTime`, new `lastUpdateTime`; launches to the new home with the visible music bar | VERIFIED |
| Stability (release, fresh-install session) | 0 crash in the crash buffer; logcat check crash buffer empty for com.sonicsphere and no `am_anr` / `am_crash` event for the release session (the `anr_2026-12-26-17-08-46-867` trace on disk belongs to the earlier debug session) | VERIFIED (release build) |
| Stability (debug session) | One ANR dialog appeared while heavy adb input automation ran on a debug build with background Gradle compiles saturating the emulator's 2 vCPUs; the app process was then closed through the dialog ("user request after error"). Not reproduced on the release APK. | Observed (debug only) |

Previously verified on v0.5.1.1-alpha01 (not re-run in full on v0.6.0): seek via the progress bar
(0:38 → 2:44), simulated incoming call (pause on focus loss, resume after cancel), screen-off
playback, overlay panel, audio-route changes on the legacy demo, head-tracking sensor injection.

### 6.3 Verification levels

- **Numerically verified (JVM):** DSP effects, spatial layers, limiter/headroom, A/B alignment and
  loudness match, plan crossfade, SMART analysis/tempo/confidence/stability, MIX & SMART plans with
  bypass and quick layers, end-of-queue activity rule, resampler, library/queue/error policy,
  `PlasmaControl` mapping, help content.
- **Emulator verified:** everything in §6.2.
- **Physical-device verified:** nothing (no device available).
- **Listening tests outstanding:** every audible claim: differences between 3D/4D/8D/16D/360°,
  A/B by ear, SMART/MIX audible benefit, loudness matching by ear, Bluetooth/headset behaviour,
  latency, underruns, battery, thermal.

---

## 7. Remaining technical limitations

1. **Spatial modes are stereo binaural approximations** (ITD/ILD panning, orbit modulation,
   multilayer and room/HRTF-lite filters, stereo widening), not true multichannel or object audio.
   "360°" is an immersive stereo field, "4D/8D/16D" add motion and layers on top of stereo; none of
   them can place sound behind the listener with headphone-grade accuracy beyond the simplified
   HRTF model. Listening tests are required to judge them.
2. **No system-wide processing:** Android public APIs do not allow an equaliser/effect on another
   app's audio session, and no global effect exists without root/privilege. Sonic Sphere processes
   its own sources (local files, internal generator); `AudioPlaybackCapture` remains an experimental
   copy path with MediaProjection consent.
3. **SMART octave ambiguity:** tempo detection can confuse half/double tempo; BPM is hidden below a
   confidence of 0.60. Classification uses simple spectral/temporal rules; uncertain material can
   still switch profile after the dwell time (4.5 s minimum, anti-oscillation window).
4. **MIX has no control on the HTML pages:** reachable from the tools drawer (long-press logo →
   MIX) or the 4×2 widget. MIX start/stop was not run end-to-end on the release build in this
   session (engine behaviour verified by JVM tests).
5. **HTML-owned interface limits:** language options only translate `settings.html`; the light
   theme only exists in `settings.html`; some pages still contain hard-coded sample text before the
   first state push (visible for ~1 s during page load on a slow emulator); the power orb means
   "processing ON/OFF" (engine toggle) and starts playback only from its OFF state.
6. **Notification artwork:** SystemUI logs `FileNotFoundException` for the app-private `file://`
   artwork URI; the notification media card shows title/controls and the in-app sheet shows the
   cover. Cosmetic.
7. **Playlist rebuild on shuffle** re-prepares the queue (short re-buffer, a few hundred ms on a
   phone; a couple of seconds on the emulator).
8. **SMART/decision values are not persisted across restarts:** the app restarts in standby with the
   saved mode and quick tones; SMART must be re-enabled by the user.
9. **Automation modes reset to static after process restart** (by design, not persisted).
10. **Legacy tools screens** (Compose) remain reachable only through the long-press tools drawer;
    the tutorial dialog lives there and is not shown at first launch on the Plasma root.

---

## 8. Features still requiring physical-device validation

- Any audible result: mode differences, A/B by ear, SMART/MIX benefit, EQ/bass/clarity, distortion,
  loudness consistency.
- Real-time performance on a phone CPU: underruns, latency (AudioTrack buffer), CPU, memory,
  battery, thermal behaviour, background endurance.
- Wired headset and Bluetooth: connection/disconnection (`AUDIO_BECOMING_NOISY`), route changes,
  Bluetooth headset profile auto-switch, media buttons on a headset.
- Real interruptions: phone calls, alarms, other apps taking audio focus, notifications sounds.
- Lock screen media controls and system media output switcher.
- Overlay permission flow on a retail ROM, widget 2×1 and 4×2 on a retail launcher after reboot.
- `AudioPlaybackCapture` with real third-party sources.
- Head-tracking approximation with real sensors, recentring in hand.
- Upgrade from the published v0.5.1.1 APK installed from GitHub on a real phone (signature and
  shared preferences path verified here with the same APKs on the emulator).

---

## 9. Installation, first launch and manual HTML changes (owner)

### Install

1. Download `SonicSphere.apk` from the `v0.6.0-alpha01` release (link in README) and open it; allow
   installation from this source if Android asks. Updating over v0.5.x works (same signing key,
   higher versionCode).
2. Open **Sonic Sphere**. The home page shows the orb (`STANDBY` until playback starts), the mode
   card `3D Spatial`, and the music bar **"Importer de la musique — Appuyer pour importer"**.
3. Tap the music bar (or its library icon) → **+ Importer** → choose audio files (MP3, M4A/AAC,
   OGG/Vorbis, FLAC, WAV; files are referenced in place, not copied).
4. Tap a track in the sheet: playback starts immediately; the first time, allow notifications so the
   media controls are visible. The mini-player on the home page controls play/pause/previous/next
   and seeking.
5. Core controls: mode buttons (3D/4D/8D/16D/360), BASS/CLARITY/SPACE, PRESET, SMART card; Studio
   tab for EQ/Bass/Clarity/Widener/Warmth and A/B; Settings via the header icon; the tools drawer
   (long press the logo) for MIX, SMART details, devices, diagnostics, guide, overlay, legacy demo.

### Manual changes recommended in the seven HTML pages (not made here)

| Page | Recommended change |
|---|---|
| `modes.html`, `studio.html`, `presets.html`, `visualizer.html` | Replace the inert `<button aria-label="Settings">` with the same `<a href="../plasma-settings/PlasmaSettings.html">` used by `home.html` (currently routed by `bridge.js`). |
| `home.html` | Make the power orb also start playback from standby (or label it "Traitement"), because it currently toggles processing; keep the mini-player as the playback control. |
| All pages | If English/Spanish/German must apply outside `settings.html`, provide the translated strings for those pages; the app only supplies state, not translations. |
| `modes.html` / `home.html` | Optional MIX control (e.g. a `data-sonic-mix` button) if MIX should be reachable without the tools drawer. |
| All pages | Light theme classes exist only in `settings.html`; add variants if "Clair" must apply everywhere. |

---

## 10. Realistic assessment: does Sonic Sphere now fulfil its original purpose?

**Partially — the core is real and now works as an installed product, but audible quality is still
unverified and several advertised capabilities are approximations or impossible on Android.**

What is solid after this version:

- A user who installs the APK can see immediately how to import music, play real decoded files,
  switch real spatial modes, use SMART on real PCM, compare original vs processed audio in every
  automation mode, use the Studio, control playback from the notification, lock-screen media
  session and widgets, and find the library, queue, position and settings again after a restart.
- Every control audited in the P0/P1 scope is wired to `EngineCore`; the bypass, quick-tone and
  end-of-queue defects that made parts of the product look functional without being functional are
  fixed and covered by tests.
- Nothing is claimed about sound that was not measured: no fake effect was added, and the UI now
  names what is really applied (SMART · profile).

What prevents calling it fully complete:

- **No listening test and no physical device.** The spatial modes, SMART/MIX benefit, headphone
  rendering, latency and battery remain unverified on real hardware.
- 3D/4D/8D/16D/360° are simplified stereo binaural effects, not object-based or multichannel audio;
  head tracking is a phone-orientation approximation; native/camera tracking is not implemented.
- System-wide processing of other apps is not possible with the public Android API and is not
  offered.
- Remaining interface gaps belong to the HTML pages owned by the project owner (MIX entry, language
  and light theme coverage, orb semantics) and are listed in §9.

Verdict: **the P0 and P1 product gaps identified are closed and verified to the extent possible
without audio hardware; the product is functionally coherent and honest for an alpha release, with
audible and hardware validation as the main outstanding work.**

---

## 11. Release publication — VERIFIED

Checked on 26/12/2026 after publication of `v0.6.0-alpha01`:

| Check | Result | Status |
|---|---|---|
| Branch `v0.6.0-alpha01`, `main` and tag `v0.6.0-alpha01` on GitHub | All three at commit `a0680d6` (`git ls-remote`) | VERIFIED |
| Release metadata (GitHub API) | id `498695592`, tag `v0.6.0-alpha01`, `prerelease=true`, `draft=false`, published 2026-12-26T17:52:35Z; assets `SonicSphere.apk` 27 339 117 bytes and `SonicSphere.apk.sha256` 82 bytes | VERIFIED |
| Anonymous download of the release APK | Byte-identical to the local signed build (`cmp` OK); SHA-256 `f285900bb85a58d3ea1a3384513462e7bc1f0ad424d18a65f7bb1a62ad2ec5c3`; GitHub asset digest `sha256:f285900bb85a58d3…` | VERIFIED |
| `.sha256` asset | Contains the same hash (`f285900b…  SonicSphere.apk`) | VERIFIED |
| Previous releases preserved | `v0.1.0-alpha01`, `v0.2.0-alpha01`, `v0.3.0-alpha01`, `v0.4.0-alpha01`, `v0.5.0-alpha01`, `v0.5.1-alpha01`, `v0.5.1.1-alpha01` still listed with unchanged ids and asset sizes; tags unchanged | VERIFIED |
| "Latest release" (non-prerelease) | Still `v0.5.0-alpha01` (the new release is a pre-release, as intended) | VERIFIED |
| Temporary publication workflow | Removed: `main` has no `.github/workflows/ops-push.yml` | VERIFIED |
