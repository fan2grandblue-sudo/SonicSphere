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
)
