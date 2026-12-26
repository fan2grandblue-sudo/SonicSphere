package com.sonicsphere.core.studio

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig

/** Bass Engine modes. All map to real DSP blocks already present in EngineCore. */
enum class BassMode(val label: String, val detail: String) {
    OFF("Désactivé", "Aucun traitement de basses."),
    BOOST("Bass Boost", "Shelf basse borné (max +9 dB à 90 Hz), sans harmoniques ajoutées."),
    ENHANCE("Bass Enhancement", "Shelf basse + harmoniques générées pour les petits haut-parleurs."),
    ADAPTIVE("Adaptive Bass", "Renfort dynamique : monte si le contenu manque de graves, s'efface s'ils dominent."),
}

/** Clarity Engine modes. */
enum class ClarityMode(val label: String, val detail: String) {
    OFF("Désactivé", "Aucun traitement de clarté."),
    VOCAL("Voix / présence", "Présence vocale (≈ 2,8 kHz), chaleur contrôlée, réduction de l'agressivité (≈ 6,5 kHz)."),
    DIALOGUE("Dialogues / podcast", "Intelligibilité prioritaire : présence 2–4 kHz, basses allégées, chaleur légère."),
}

/** Named equaliser curves (10 bands, ±9 dB max in the Studio). */
/** Extra Studio switches from the Plasma Studio page: real Stereo Widening and Tube Warmth layers. */
object StudioExtras {
    fun layers(widener: Boolean, warmth: Boolean): List<LayerConfig> {
        val out = ArrayList<LayerConfig>(2)
        if (widener) out += LayerConfig(
            id = "studio_widener", type = EffectType.STEREO_WIDENING, enabled = true, mix = 0.88f, gainDb = 0f,
            params = mapOf("width" to 1.9f, "bassMono" to 140f, "protectMono" to 1f),
        )
        if (warmth) {
            // "Tube Warmth" is a real warm tonal tilt (EQ), not a lamp saturation stage.
            val curve = floatArrayOf(2f, 2.5f, 2.5f, 2f, 1f, 0.5f, -0.5f, -1f, -1.5f, -2f)
            val params = LinkedHashMap<String, Float>(curve.size)
            for (i in curve.indices) params["band$i"] = curve[i]
            out += LayerConfig(id = "studio_warmth", type = EffectType.CUSTOM_EQ, enabled = true, mix = 1f, gainDb = 0f, params = params)
        }
        return out
    }
}

object EqPresets {
    const val FLAT_NAME = "Plat"

    val presets: List<Pair<String, List<Float>>> = listOf(
        FLAT_NAME to List(10) { 0f },
        "Basses" to listOf(4f, 3.5f, 2.5f, 1f, 0f, 0f, 0.5f, 1f, 1.5f, 2f),
        "Voix" to listOf(-2f, -1.5f, -0.5f, 0.5f, 1.5f, 2.5f, 3f, 2f, 1f, 0f),
        "Live" to listOf(2f, 1.5f, 0.5f, 0f, -0.5f, 0.5f, 1.5f, 2f, 2.5f, 2.5f),
        "Nuit" to listOf(-3f, -2f, -1f, 0f, 1f, 1.5f, 1.5f, 0.5f, -0.5f, -1.5f),
        "Rock" to listOf(3f, 2.5f, 1.5f, 0f, -1f, 0f, 1.5f, 2.5f, 3f, 2.5f),
        "Classique" to listOf(1.5f, 1f, 0f, 0f, 0f, 0.5f, 1f, 1.5f, 2f, 2.5f),
    )
}

/**
 * Snapshot of the Studio controls. [toLayers] converts it to real layers
 * understood by the DSP graph; every value is clamped to a safe range so
 * excessive gains cannot be stored.
 */
data class StudioState(
    val eqBands: List<Float> = List(EQ_BANDS) { 0f },
    val eqEnabled: Boolean = true,
    val bassMode: BassMode = BassMode.OFF,
    val bassIntensity: Float = 0.7f,
    val bassDepth: Float = 6f,
    val bassHarmonics: Float = 0.35f,
    val clarityMode: ClarityMode = ClarityMode.OFF,
    val clarityIntensity: Float = 0.6f,
    val clarityPresence: Float = 3.5f,
    val clarityDeharsh: Float = 0.6f,
) {
    /** Returns a clamped, NaN-free copy. */
    fun sanitized(): StudioState = copy(
        eqBands = List(EQ_BANDS) { i ->
            val v = eqBands.getOrElse(i) { 0f }
            if (v.isNaN()) 0f else v.coerceIn(-MAX_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
        },
        bassIntensity = safe(bassIntensity, 0f, 1f, 0.7f),
        bassDepth = safe(bassDepth, 0f, MAX_BASS_DB, 6f),
        bassHarmonics = safe(bassHarmonics, 0f, 1f, 0.35f),
        clarityIntensity = safe(clarityIntensity, 0f, 1f, 0.6f),
        clarityPresence = safe(clarityPresence, 0f, MAX_CLARITY_PRESENCE_DB, 3.5f),
        clarityDeharsh = safe(clarityDeharsh, 0f, 1f, 0.6f),
    )

    /** Converts the Studio snapshot into DSP layers (EQ, Bass Engine, Clarity). */
    fun toLayers(): List<LayerConfig> {
        val s = sanitized()
        val out = ArrayList<LayerConfig>(3)
        if (s.eqEnabled && s.eqBands.any { kotlin.math.abs(it) >= 0.05f }) {
            val params = LinkedHashMap<String, Float>(EQ_BANDS)
            for (i in 0 until EQ_BANDS) params["band$i"] = s.eqBands[i]
            out += LayerConfig(id = "studio_eq", type = EffectType.CUSTOM_EQ, enabled = true, mix = 1f, params = params)
        }
        when (s.bassMode) {
            BassMode.OFF -> Unit
            BassMode.BOOST -> out += LayerConfig(
                id = "studio_bass", type = EffectType.BASS_ENHANCE, mix = s.bassIntensity,
                params = mapOf("boost" to s.bassDepth, "harmonics" to 0f),
            )
            BassMode.ENHANCE -> out += LayerConfig(
                id = "studio_bass", type = EffectType.BASS_ENHANCE, mix = s.bassIntensity,
                params = mapOf("boost" to s.bassDepth, "harmonics" to s.bassHarmonics),
            )
            BassMode.ADAPTIVE -> out += LayerConfig(
                id = "studio_bass", type = EffectType.ADAPTIVE_BASS, mix = s.bassIntensity,
                params = mapOf("maxBoost" to s.bassDepth, "target" to 0.35f),
            )
        }
        when (s.clarityMode) {
            ClarityMode.OFF -> Unit
            ClarityMode.VOCAL -> out += LayerConfig(
                id = "studio_clarity", type = EffectType.VOCAL_CLARITY, mix = s.clarityIntensity,
                params = mapOf("presence" to s.clarityPresence, "warmth" to 1f, "deharsh" to s.clarityDeharsh),
            )
            ClarityMode.DIALOGUE -> out += LayerConfig(
                id = "studio_clarity", type = EffectType.DIALOGUE, mix = s.clarityIntensity,
                params = mapOf("intelligibility" to (s.clarityPresence / MAX_CLARITY_PRESENCE_DB).coerceIn(0f, 1f), "warmth" to 0.3f),
            )
        }
        return out.mapIndexed { i, l -> l.copy(order = i) }
    }

    /**
     * Stable one-line encoding used by EngineHub to save the Studio session
     * automatically (restored when the Studio tab is reopened or the app restarts).
     */
    fun encode(): String {
        val s = sanitized()
        return "1;" +
            (if (s.eqEnabled) "1" else "0") + ";" +
            s.eqBands.joinToString(",") { fmt(it) } + ";" +
            s.bassMode.name + ";" +
            fmt(s.bassIntensity) + ";" +
            fmt(s.bassDepth) + ";" +
            fmt(s.bassHarmonics) + ";" +
            s.clarityMode.name + ";" +
            fmt(s.clarityIntensity) + ";" +
            fmt(s.clarityPresence) + ";" +
            fmt(s.clarityDeharsh)
    }

    /** Short human-readable summary of what is active. */
    fun summary(): String {
        val parts = ArrayList<String>()
        if (eqEnabled && eqBands.any { kotlin.math.abs(it) >= 0.05f }) parts += "EQ"
        if (bassMode != BassMode.OFF) parts += bassMode.label
        if (clarityMode != ClarityMode.OFF) parts += clarityMode.label
        return if (parts.isEmpty()) "Aucun traitement" else parts.joinToString(" · ")
    }

    companion object {
        const val EQ_BANDS = 10
        const val MAX_EQ_GAIN_DB = 9f
        const val MAX_BASS_DB = 9f
        const val MAX_CLARITY_PRESENCE_DB = 6f
        val EQ_FREQS: List<String> = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

        private fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.3f", v)

        private fun safe(v: Float, lo: Float, hi: Float, fallback: Float): Float =
            if (v.isNaN()) fallback else v.coerceIn(lo, hi)

        /** Decodes [encode] output; any malformed value falls back to a fresh neutral Studio. */
        fun decode(raw: String?): StudioState {
            if (raw.isNullOrBlank()) return StudioState()
            val p = raw.split(';')
            if (p.size != 11 || p[0] != "1") return StudioState()
            val bands = p[2].split(',').mapNotNull { it.trim().toFloatOrNull() }
            if (bands.size != EQ_BANDS) return StudioState()
            val bass = BassMode.entries.firstOrNull { it.name == p[3] } ?: return StudioState()
            val clarity = ClarityMode.entries.firstOrNull { it.name == p[7] } ?: return StudioState()
            return StudioState(
                eqBands = bands,
                eqEnabled = p[1] == "1",
                bassMode = bass,
                bassIntensity = p[4].toFloatOrNull() ?: 0.7f,
                bassDepth = p[5].toFloatOrNull() ?: 6f,
                bassHarmonics = p[6].toFloatOrNull() ?: 0.35f,
                clarityMode = clarity,
                clarityIntensity = p[8].toFloatOrNull() ?: 0.6f,
                clarityPresence = p[9].toFloatOrNull() ?: 3.5f,
                clarityDeharsh = p[10].toFloatOrNull() ?: 0.6f,
            ).sanitized()
        }
    }
}
