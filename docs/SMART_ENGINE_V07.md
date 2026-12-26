# Sonic Sphere — SMART engine v0.7

## Goal

Analyse the decoded PCM in real time and adapt the DSP profile automatically. Distinct from MIX
(rule-based scenes, no signal analysis).

## Analysis (`SignalAnalyzer`, pre-DSP PCM)

- 10-band spectrum, spectral flux, tempo via phase coherence, silence/clipping detection.
- Transient/onset flags, RMS/peak, dominant frequency.

## Decision

- Dwell 4.5 s minimum + hold 1.2 s + anti-oscillation window before switching profile.
- Classification rules: calm → soft spatialisation; dynamic → energetic; electronic → bass/space;
  orchestral → depth/separation.
- Decision intensity scales every layer (quick tones included) via `AutomationStack.scaleForIntensity`.
- Frozen motion on silence (orbit speed/rhythm zeroed).

## Controls

- Enable/disable (`startSmart` / `stopSmart`), lock to a profile (`lockSmart`), clear history
  (`clearSmartHistory`), config (`updateSmartConfig`): thresholds, dwell, intensity range, locked profile.
- Decisions are published (`smartDecision`, `tempoBpm`, `tempoConfidence`) and shown in the UI
  (`SMART · <profile>`). Tempo hidden below 0.60 confidence.

## Safety

- `SmartEngine.reset()` is thread-safe: the audio thread calls `resetAnalysis()` (volatile flag +
  invalidate published snapshot), executed at the start of `analyze()`; decision/candidate/history
  stay owned by the control thread.
- No cloud dependency: everything runs locally.
- Adaptations are gradual (dwell + hold + crossfade); no brutal switches.

## Persistence (v0.7)

- Automation flag persisted; SMART engine re-initialised on restart (`smart.updateConfig` +
  `smart.reset`). Decisions are NOT persisted (restart in standby for audio, automation restored).

## Limits

- Tempo octave ambiguity (half/double); BPM hidden below 0.60 confidence.
- Simple spectral/temporal classification; uncertain material may switch after dwell time.
- Audible benefit NOT VERIFIED (no listening test).