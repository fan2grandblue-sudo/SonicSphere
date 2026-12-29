package com.sonicsphere.core.engine

/**
 * Pure, unit-testable builders of the effective layer stack used by every automation path
 * (static mode, MIX and SMART). [com.sonicsphere.service.EngineHub] is bound to Android and
 * cannot run in JVM tests; keeping these rules in pure Kotlin lets the regression tests check
 * what the engine will really process:
 *
 *  - the Home Bass / Clarity / Space quick controls add real DSP layers in every mode;
 *  - SMART's decision intensity scales every layer, quick-tone layers included;
 *  - frozen motion (silence detected by SMART) stops the orbit layers;
 *  - the A/B bypass switch is carried unchanged by every automation plan so the original
 *    signal can always be compared with the processed one.
 */
object AutomationStack {

    /**
     * v0.25: layers that would duplicate the music spatial stage when the SMART identities are
     * active (spatial widening, bass shaping, dynamics). They are removed from the engine plan so
     * the stage is the single owner of width / depth / focus / bass / dynamics; tonal, EQ, voice
     * (VOCAL_CLARITY) and the Home quick layers are kept.
     */
    private val V025_STAGE_OWNED = setOf(
        EffectType.SPATIAL_3D, EffectType.ORBIT_4D, EffectType.ORBIT_8D, EffectType.LAYER_16D,
        EffectType.IMMERSIVE, EffectType.AMBISONICS, EffectType.BINAURAL, EffectType.REVERB,
        EffectType.HAAS_SPACE, EffectType.CROSSFEED, EffectType.STEREO_WIDENING,
        EffectType.BASS_ENHANCE, EffectType.ADAPTIVE_BASS,
        EffectType.COMPRESSOR, EffectType.LOUDNESS_BALANCE, EffectType.LIMITER,
        EffectType.ADAPTIVE, EffectType.NIGHT_MODE,
    )

    /** v0.25: removes the layers duplicated by the music spatial stage (quick layers kept). */
    fun stripForV025(layers: List<LayerConfig>): List<LayerConfig> =
        layers.filter { it.id.startsWith("quick_") || it.type !in V025_STAGE_OWNED }

    /** v0.25: types removed from the engine plan (diagnostics). */
    fun strippedTypesForV025(layers: List<LayerConfig>): List<String> =
        layers.filter { !it.id.startsWith("quick_") && it.type in V025_STAGE_OWNED }.map { it.type.label }.distinct()

    /**
     * One complete processing plan: [layers] is the user-facing stack (state, conflicts,
     * visualizer), [engineLayers] is what is sent to EngineCore (same stack for MIX, scaled
     * by the SMART decision intensity for SMART), [bypass] is the A/B switch and [label] the
     * human-readable source name.
     */
    data class Plan(
        val layers: List<LayerConfig>,
        val bypass: Boolean,
        val label: String,
        val engineLayers: List<LayerConfig> = layers,
    )

    /** Appends the Home quick-tone layers (Bass, Clarity, Space) to [base] when they are active. */
    fun withQuickLayers(base: List<LayerConfig>, bassDb: Float, clarity: Float, space: Float): List<LayerConfig> {
        val b = if (bassDb.isNaN()) 0f else bassDb.coerceIn(0f, 12f)
        val c = if (clarity.isNaN()) 0f else clarity.coerceIn(0f, 1f)
        val s = if (space.isNaN()) 0f else space.coerceIn(0f, 1f)
        if (b < 0.05f && c < 0.005f && s < 0.005f) return base
        val out = ArrayList<LayerConfig>(base.size + 3)
        out.addAll(base)
        if (b >= 0.05f) out += LayerConfig(
            id = "quick_bass", type = EffectType.BASS_ENHANCE, enabled = true,
            mix = (0.35f + 0.65f * b / 12f).coerceIn(0f, 1f), gainDb = 0f,
            params = mapOf("boost" to b, "harmonics" to 0.3f),
        )
        if (c >= 0.005f) out += LayerConfig(
            id = "quick_clarity", type = EffectType.VOCAL_CLARITY, enabled = true, mix = 1f, gainDb = 0f,
            params = mapOf("presence" to (c * 6f).coerceIn(0f, 6f), "warmth" to 1f, "deharsh" to 0.6f),
        )
        if (s >= 0.005f) out += LayerConfig(
            id = "quick_space", type = EffectType.SPATIAL_3D, enabled = true, mix = 1f, gainDb = 0f,
            params = mapOf(
                "focus" to 0f,
                "width" to (0.25f + 0.7f * s).coerceIn(0f, 1f),
                "depth" to (0.25f * s).coerceIn(0f, 1f),
                "elevation" to 0f,
                "hrtf" to (0.45f * s).coerceIn(0f, 1f),
                "stereoKeep" to (1f - 0.45f * s).coerceIn(0f, 1f),
            ),
        )
        return out.mapIndexed { i, l -> l.copy(order = i) }
    }

    /** Freezes moving spatial layers (silence detected by SMART): speed and rhythm-sync are zeroed. */
    fun freezeMotion(layers: List<LayerConfig>): List<LayerConfig> = layers.map { l ->
        if (l.type == EffectType.ORBIT_4D || l.type == EffectType.ORBIT_8D || l.type == EffectType.LAYER_16D) {
            l.copy(params = l.params + ("speed" to 0f) + ("rhythm" to 0f))
        } else l
    }

    /**
     * Scales every layer mix by SMART's decision intensity, independent of the global intensity.
     * EngineCore multiplies each mix by [masterIntensity] afterwards; the factor is computed so
     * the final wet amount equals `layer.mix * decisionIntensity`.
     */
    fun scaleForIntensity(layers: List<LayerConfig>, decisionIntensity: Float, masterIntensity: Float): List<LayerConfig> {
        val m = if (masterIntensity.isNaN()) 0f else masterIntensity.coerceIn(0f, 1.5f)
        val d = if (decisionIntensity.isNaN()) 0f else decisionIntensity.coerceIn(0f, 1f)
        val factor = (d / maxOf(m, 0.001f)).coerceIn(0f, 1f)
        return layers.map { it.copy(mix = (it.mix * factor).coerceIn(0f, 1f)) }
    }

    /** Effective plan of the MIX automation for one frame: scene layers + quick layers, bypass kept. */
    fun mixPlan(
        sceneLayers: List<LayerConfig>,
        sceneName: String,
        bypass: Boolean,
        bassDb: Float,
        clarity: Float,
        space: Float,
    ): Plan = Plan(
        layers = withQuickLayers(sceneLayers, bassDb, clarity, space),
        bypass = bypass,
        label = "MIX · $sceneName",
    )

    /** Effective plan of SMART: profile layers + quick layers, optional frozen motion, scaled intensity, bypass kept. */
    fun smartPlan(
        profileLayers: List<LayerConfig>,
        profileName: String,
        freezeMotion: Boolean,
        bypass: Boolean,
        bassDb: Float,
        clarity: Float,
        space: Float,
        decisionIntensity: Float,
        masterIntensity: Float,
        envDepth: Float = 0f,
        envWidth: Float = 0f,
        envDiffusion: Float = 0f,
        envAmbience: Float = 0f,
    ): Plan {
        val base = withQuickLayers(profileLayers, bassDb, clarity, space)
        val frozen = if (freezeMotion) freezeMotion(base) else base
        // Dynamic Environment: a subtle, real SPATIAL_3D layer driven by SMART measurements.
        val d = if (envDiffusion.isNaN()) 0f else envDiffusion.coerceIn(0f, 1f)
        val w = if (envWidth.isNaN()) 0f else envWidth.coerceIn(0f, 1f)
        val dp = if (envDepth.isNaN()) 0f else envDepth.coerceIn(0f, 1f)
        val dynamic = if (d >= 0.03f && (w >= 0.02f || dp >= 0.02f)) frozen + LayerConfig(
            id = "smart_dynamic_env", type = EffectType.SPATIAL_3D, enabled = true,
            mix = (0.35f * d).coerceIn(0f, 0.30f), gainDb = 0f,
            params = mapOf(
                "focus" to 0f,
                "width" to w,
                "depth" to dp,
                "elevation" to 0f,
                "hrtf" to (0.25f * d).coerceIn(0f, 0.35f),
                "stereoKeep" to (1f - 0.35f * w).coerceIn(0f, 1f),
            ),
            order = frozen.size,
        ) else frozen
        // v0.8 SMART Immersive ambience: short reverb layer, at most 8 % wet, driven by diffusion.
        val amb = if (envAmbience.isNaN()) 0f else envAmbience.coerceIn(0f, 1f)
        val layers = if (amb >= 0.08f) dynamic + LayerConfig(
            id = "smart_ambience", type = EffectType.REVERB, enabled = true,
            mix = (0.08f * amb).coerceIn(0f, 0.08f), gainDb = 0f,
            params = mapOf("room" to 0.62f, "damping" to 0.55f, "width" to 0.9f, "preDelay" to 30f),
            order = dynamic.size,
        ) else dynamic
        return Plan(
            layers = layers,
            bypass = bypass,
            label = "SMART · $profileName",
            engineLayers = scaleForIntensity(layers, decisionIntensity, masterIntensity),
        )
    }

    /**
     * v0.9 SMART Immersive: the plan is built ONLY from the ArtisticDirector layers (never from a
     * preset profile stack). Quick-tone layers and the A/B bypass stay effective, motion is frozen
     * on silence, and every layer mix is scaled by the decision intensity and the master intensity.
     */
    fun artisticPlan(
        artisticLayers: List<LayerConfig>,
        label: String,
        freezeMotion: Boolean,
        bypass: Boolean,
        bassDb: Float,
        clarity: Float,
        space: Float,
        decisionIntensity: Float,
        masterIntensity: Float,
    ): Plan {
        val base = withQuickLayers(artisticLayers, bassDb, clarity, space)
        val frozen = if (freezeMotion) freezeMotion(base) else base
        return Plan(
            layers = frozen,
            bypass = bypass,
            label = label,
            engineLayers = scaleForIntensity(frozen, decisionIntensity, masterIntensity),
        )
    }
}
