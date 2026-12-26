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
    ): Plan {
        val base = withQuickLayers(profileLayers, bassDb, clarity, space)
        val layers = if (freezeMotion) freezeMotion(base) else base
        return Plan(
            layers = layers,
            bypass = bypass,
            label = "SMART · $profileName",
            engineLayers = scaleForIntensity(layers, decisionIntensity, masterIntensity),
        )
    }
}
