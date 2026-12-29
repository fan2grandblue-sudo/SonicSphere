package com.sonicsphere.core.atmosphere

/**
 * v0.20: live, honest diagnostics of the SMART Immersive 2.0 audio chain, built on the control
 * thread (EngineHub.tick) from the audio-thread telemetry and never read/written by the audio
 * thread. It separates the selected style, the applied direction style and the style actually
 * used by the engine, and reports what was really rendered (textures, event, levels, limiter).
 */
data class AtmosphereDiagnostics(
    /** Style selected by the user (persisted, UI selection). */
    val selectedStyle: AtmosphereStyle = AtmosphereStyle.DIRECTOR,
    /** Style of the latest direction plan produced by SmartImmersiveSystem. */
    val appliedStyle: AtmosphereStyle? = null,
    /** Style loaded in the AtmosphereMixer (engine). */
    val engineStyle: AtmosphereStyle? = null,
    /** True when the user switched SMART Immersive ambience on and SMART is running. */
    val requestedActive: Boolean = false,
    /** True when the mixer bus is enabled on the audio thread. */
    val busEnabled: Boolean = false,
    /** True when the bus is enabled and the last block actually rendered something. */
    val busActive: Boolean = false,
    /** Analysis source text (local fallback or real model) and confidence (0..1). */
    val analysisSource: String = "",
    val analysisConfidence: Float = 0f,
    val usesLocalFallback: Boolean = true,
    val phase: String = "",
    val section: String = "",
    val noOp: Boolean = false,
    val appliedToAudio: Boolean = false,
    val justification: String = "",
    /** Latest musical event detected by the analysis (label), if any. */
    val detectedEvent: String = "",
    /** Event selected by the direction for the latest plan (label), if any. */
    val selectedEvent: String = "",
    /** Event currently playing or last event really rendered by the mixer (label). */
    val renderedEvent: String = "",
    /** Textures selected by the direction (names). */
    val selectedTextures: List<String> = emptyList(),
    /** Textures that really contributed in the last rendered block (names). */
    val renderedTextures: List<String> = emptyList(),
    /** Requested style-level gain of every selected texture (name -> level). */
    val requestedLayerGains: String = "",
    /** Smoothed/rendered gain of every texture that currently contributes. */
    val renderedLayerGains: String = "",
    /** Audio-thread measurements of the atmosphere bus. */
    val bedRmsDb: Float = -120f,
    val bedPeak: Float = 0f,
    val musicPeak: Float = 0f,
    val outputPeak: Float = 0f,
    /** Clipping margin of the final output: 20*log10(1 / outputPeak) in dBFS. */
    val headroomDb: Float = 0f,
    /** Share of atmosphere-active blocks where the final limiter applied > 0.05 dB (0..100). */
    val limiterActivityPct: Float = 0f,
    /** Limiter gain reduction of the last atmosphere-active block (dB, >= 0). */
    val limiterGrDb: Float = 0f,
    /** Gentle music duck currently applied to make room for the bed (dB, <= 0). */
    val musicDuckDb: Float = 0f,
    val eventsPlayed: Long = 0L,
    val eventsCompleted: Long = 0L,
    val activeBlocks: Long = 0L,
    /** Milliseconds since the last atmosphere-active audio block, or -1 if none yet. */
    val lastActivityAgeMs: Long = -1L,
    // ---- v0.21 musical intelligence, scene direction and spherical propagation.
    /** Heuristic musical context estimated locally ("Épique", "Calme", …). */
    val character: String = "",
    val characterConfidence: Float = 0f,
    val characterReason: String = "",
    /** Current artistic scene ("Ouverture onirique", "Repos artistique", …). */
    val scene: String = "",
    /** Seconds remaining before the scene ends / before the artistic rest ends. */
    val sceneRemainingSec: Int = 0,
    /** True during an artistic rest: no effect at all, the music stays intact. */
    val rest: Boolean = false,
    val restRemainingSec: Int = 0,
    /** Selected / rendered spherical propagation bloom (label), if any. */
    val sphereSelected: String = "",
    val sphereRendered: String = "",
    val spheresPlayed: Long = 0L,
    val spheresCompleted: Long = 0L,
    // ---- v0.23 Cinematic stage bus (event-driven staging through the spatial engine).
    /** Rendering path really in use: "DIRECTOR (bus d'ambiance v0.22)" or "CINEMATIC (scène événementielle)". */
    val stageMode: String = "",
    /** Musical event detected by the v0.23 detector at the latest tick (label). */
    val stageDetectedEvent: String = "",
    val stageEventConfidence: Float = 0f,
    /** Detection -> decision latency of the last event (ms, measured on the control thread). */
    val stageEventLatencyMs: Int = -1,
    val stageEventReason: String = "",
    /** Scene chosen by the director and its remaining time (or rest). */
    val stageScene: String = "",
    val stageSceneRemainingSec: Int = 0,
    val stageRest: Boolean = false,
    val stageRestRemainingSec: Int = 0,
    val stageNoOp: Boolean = false,
    val stageReason: String = "",
    /** Sound / movement chosen by the director (what the plan requested). */
    val stageSoundSelected: String = "",
    val stageMovementSelected: String = "",
    val stageSoundFamily: String = "",
    /** Sound / movement REALLY rendered by the audio engine (telemetry of the stage bus). */
    val stageSoundRendered: String = "",
    val stageMovementRendered: String = "",
    val stageRenderedAgeMs: Long = -1L,
    val stageBusEnabled: Boolean = false,
    val stageBusActive: Boolean = false,
    val stageBedRmsDb: Float = -120f,
    val stageBedPeak: Float = 0f,
    val stageMusicPeak: Float = 0f,
    val stageDuckDb: Float = 0f,
    val stageActiveVoices: Int = 0,
    val stageCuesPlayed: Long = 0L,
    val stageCuesCompleted: Long = 0L,
    val stageCuesDropped: Long = 0L,
    val stageCuesInWindow: Int = 0,
    // ---- v0.24 musical profile, contextual selection and real spatial gain.
    /** Musical profile estimated locally ("Électronique dense", "Calme acoustique / piano", …). */
    val stageProfile: String = "",
    val stageProfileConfidence: Float = 0f,
    /** Measured features that justify the profile (explainable, never a title/artist ID). */
    val stageProfileReason: String = "",
    /** Musical context summary (voice, bass-heavy, dense, calm, bright). */
    val stageContext: String = "",
    val stageVoicePresent: Boolean = false,
    val stageBassHeavy: Boolean = false,
    /** Compatibility score and reason of the chosen sound (or refusal). */
    val stageSoundCompatibility: Float = 0f,
    val stageSoundReason: String = "",
    val stageRefusalReason: String = "",
    val stageRefusalsTotal: Int = 0,
    /** Spatial gain requested by the director and amount really applied by the panner. */
    val stageSpatialGainRequested: Float = 0f,
    val stageSpatialGainApplied: Float = 0f,
    /** Measured side energy of the stage bus in the last block (% of bus energy). */
    val stageSpatialEnergyPct: Float = 0f,
    /** Largest lateral span (0..2) and excursion (0..1) reached by an active voice. */
    val stagePanSwing: Float = 0f,
    val stageExcursion: Float = 0f,
    /** Peak inter-aural level difference measured inside the last block (dB). */
    val stageMaxIldDb: Float = 0f,
    /** L/R energy balance of the stage bus in the last block (dB, positive = left). */
    val stageBalanceDb: Float = 0f,
    /** Peak level really injected in the mix for the stage bus (dBFS, -120 when silent). */
    val stageOutputLevelDb: Float = -120f,
    /** Spatial engine state description (stage version, panner, style strength). */
    val stageSpatialEngine: String = "",
    // ---- v0.25 music-spatial identities (DIRECTOR / CINEMATIC / DREAMSCAPE): the music itself is
    // processed; no sound, texture or cue is added. All fields come from the control thread
    // (director) and from the audio-thread telemetry snapshot of MusicSpatialStageV025.
    val v025Path: String = "",
    val v025Moment: String = "",
    val v025MomentConfidence: Float = 0f,
    val v025Section: String = "",
    val v025Movement: String = "",
    val v025DirectiveReason: String = "",
    val v025Active: Boolean = false,
    val v025Neutral: Boolean = false,
    val v025GuardianVeto: Boolean = false,
    val v025GuardianFlags: Int = 0,
    val v025GuardianReason: String = "",
    val v025GuardianChecks: String = "",
    val v025TruePeakDb: Float = -120f,
    val v025FocusElement: String = "",
    val v025FocusLevel: Int = 1,
    val v025FocusConfidence: Float = 0f,
    val v025FocusReason: String = "",
    val v025BassReason: String = "",
    val v025BassHeavy: Boolean = false,
    val v025WidthRequested: Float = 0f,
    val v025DepthRequested: Float = 0f,
    val v025FocusRequested: Float = 0f,
    val v025SphericalRequested: Float = 0f,
    val v025ReverbRequested: Float = 0f,
    val v025BassRequestedDb: Float = 0f,
    val v025ProtectVoice: Boolean = false,
    val v025AppliedWidth: Float = 0f,
    val v025AppliedDepth: Float = 0f,
    val v025AppliedFocus: Float = 0f,
    val v025AppliedSpherical: Float = 0f,
    val v025AppliedReverb: Float = 0f,
    val v025AppliedBassDb: Float = 0f,
    val v025OutPeak: Float = 0f,
    val v025InPeak: Float = 0f,
    val v025SidePct: Float = 0f,
    val v025Correlation: Float = 1f,
    val v025BalanceDb: Float = 0f,
    val v025DriftDb: Float = 0f,
    val v025RmsDeltaDb: Float = 0f,
    val v025BassDeltaDb: Float = 0f,
    val v025RestDeltaDb: Float = 0f,
    val v025Blocks: Long = 0L,
    val v025NeutralBlocks: Long = 0L,
    val v025TrimmedBlocks: Long = 0L,
    val v025GuardianReductions: Long = 0L,
    val v025PeakTrim: Float = 1f,
    val v025RmsGain: Float = 1f,
    // ---- v0.27 unified spatial engine: requested -> accepted -> applied per component, neutralisation.
    val v027Engine: String = "",
    val v027OrbitRaw: Float = 0f,
    val v027WideRaw: Float = 0f,
    val v027OrbitRequested: Float = 0f,
    val v027WideRequested: Float = 0f,
    val v027OrbitApplied: Float = 0f,
    val v027WideApplied: Float = 0f,
    val v027AzimuthHighRequested: Float = 0f,
    val v027AzimuthHighApplied: Float = 0f,
    val v027ElevationRequested: Float = 0f,
    val v027ElevationApplied: Float = 0f,
    val v027AirRequested: Float = 0f,
    val v027AirApplied: Float = 0f,
    val v027ReflectionsRequested: Float = 0f,
    val v027ReflectionsApplied: Float = 0f,
    val v027DryGainApplied: Float = 1f,
    val v027BassTrimApplied: Float = 0f,
    val v027ItdUs: Float = 0f,
    val v027ItdHighUs: Float = 0f,
    val v027BodyDeltaDb: Float = 0f,
    val v027TrimFactor: Float = 1f,
    val v027CeilingLimited: Boolean = false,
    val v027Status: String = "",
)
