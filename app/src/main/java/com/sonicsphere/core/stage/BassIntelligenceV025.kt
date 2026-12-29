package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.smart.AnalysisMetrics
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** v0.25 — bass assessment computed on the control thread from the existing analysis metrics. */
data class BassAssessment(
    val valid: Boolean = false,
    val lowRatio: Float = 0f,
    val subRatio: Float = 0f,
    val energy: Float = 0f,
    val heavy: Boolean = false,
    val present: Boolean = false,
    val reason: String = "Analyse en cours",
)

/**
 * v0.25 Bass Intelligence — common to the three modes (control thread only).
 *
 * Rules (all bounded to +-1.5 dB, applied by [MusicSpatialStageV025] to the band below 180 Hz,
 * mid only so the bass sees no added stereo side energy):
 *  - never boost a track whose bass is already heavy: the heavy flag latches with hysteresis
 *    (sub-bass >= 0.30 or low >= 0.42, released below 0.22 / 0.34) and is confirmed by the profile
 *    context; when heavy the target is 0 dB (CINEMATIC / DREAMSCAPE) or a tiny -0.4 dB (DIRECTOR);
 *  - DIRECTOR: very light adjustments only (-0.4 dB heavy, +0.4 dB when the low band is very
 *    light and the signal is audible, 0 dB otherwise);
 *  - CINEMATIC: up to +1.0 dB when the music has room in the low band and no voice; +0.3 dB max
 *    under a voice (voice protection), 0 dB when heavy;
 *  - DREAMSCAPE: up to +0.8 dB when bass is light and the passage is instrumental, with a slow
 *    variation (+-0.15 dB) when the focus engine points at the bass; 0 dB when heavy or under voice;
 *  - every rule keeps the bass in the original phase / position (no movement, no side bass).
 *
 * Honest limit: this is an energy-based low-band gain rider, not a subwoofer processor and not a
 * multiband compressor. It cannot detect resonances by frequency; it only protects the overall
 * low-band level and never raises a low band that is already strong.
 */
class BassIntelligenceV025 {
    companion object {
        const val EMA = 0.12f
        const val MAX_GAIN_DB = 1.5f
        const val SUB_HEAVY_ON = 0.30f
        const val LOW_HEAVY_ON = 0.42f
        const val SUB_HEAVY_OFF = 0.22f
        const val LOW_HEAVY_OFF = 0.34f
    }

    private var low = 0f
    private var sub = 0f
    private var ticks = 0
    private var heavy = false

    var last: BassAssessment = BassAssessment()
        private set

    fun reset() {
        low = 0f; sub = 0f; ticks = 0; heavy = false
        last = BassAssessment()
    }

    fun update(m: AnalysisMetrics, ctx: MusicalContextV024, nowMs: Long): BassAssessment {
        @Suppress("UNUSED_VARIABLE") val t = nowMs
        if (!m.valid || m.silenceMs > 1_200L) {
            last = last.copy(valid = false, reason = "Silence ou pause : basses laissées telles quelles")
            return last
        }
        ticks++
        if (ticks == 1) {
            low = m.lowRatio.coerceIn(0f, 1f); sub = m.subBassRatio.coerceIn(0f, 1f)
        } else {
            low += (m.lowRatio.coerceIn(0f, 1f) - low) * EMA
            sub += (m.subBassRatio.coerceIn(0f, 1f) - sub) * EMA
        }
        // Latch with hysteresis; the profile context can confirm the heavy state, never force a release.
        if (!heavy && (sub >= SUB_HEAVY_ON || low >= LOW_HEAVY_ON || ctx.bassHeavy)) heavy = true
        else if (heavy && sub < SUB_HEAVY_OFF && low < LOW_HEAVY_OFF && !ctx.bassHeavy) heavy = false
        val energy = ((m.rmsDb + 50f) / 34f).coerceIn(0f, 1f)
        val present = low >= 0.08f && energy >= 0.15f
        last = BassAssessment(
            valid = true, lowRatio = low, subRatio = sub, energy = energy, heavy = heavy, present = present,
            reason = "graves < 250 Hz %.2f · sub < 120 Hz %.2f · énergie %.2f → %s".format(
                low, sub, energy,
                when {
                    heavy -> "passage chargé en basses (aucun boost)"
                    present -> "basses présentes, marge disponible"
                    else -> "peu de basses (pas de boost systématique)"
                },
            ),
        )
        return last
    }

    /**
     * Requested bass gain in dB. [instrumental] = no voice protection, [bassFocus] = the focus
     * engine points at the bass in an instrumental passage, [phase] = organic phase (seconds)
     * for the tiny DREAMSCAPE variation.
     */
    fun targetGainDb(
        style: AtmosphereStyle,
        a: BassAssessment,
        voiceProtect: Boolean,
        instrumental: Boolean,
        bassFocus: Boolean,
        phase: Float,
    ): Float {
        if (!a.valid || !a.present) return 0f
        val raw = when (style) {
            AtmosphereStyle.DIRECTOR -> when {
                a.heavy -> -0.4f
                a.lowRatio < 0.14f -> 0.4f
                else -> 0f
            }
            AtmosphereStyle.CINEMATIC -> when {
                a.heavy -> 0f
                voiceProtect -> 0.3f
                else -> 1.0f
            }
            AtmosphereStyle.DREAMSCAPE -> when {
                a.heavy -> 0f
                voiceProtect -> 0f
                bassFocus && instrumental -> 0.75f + 0.15f * sin((2.0 * PI * phase).toFloat())
                instrumental -> 0.6f
                else -> 0.25f
            }
        }
        return raw.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)
    }

    fun reason(style: AtmosphereStyle, a: BassAssessment, gainDb: Float): String {
        val mode = when (style) {
            AtmosphereStyle.DIRECTOR -> "DIRECTOR : conservation du caractère original"
            AtmosphereStyle.CINEMATIC -> "CINEMATIC : profondeur si la musique le permet, jamais de boost systématique"
            AtmosphereStyle.DREAMSCAPE -> "DREAMSCAPE : variation subtile, aucun boost permanent"
        }
        return "$mode · %+.1f dB · %s".format(gainDb, a.reason)
    }

    /** True when a boost would be allowed at all (used by the quality report). */
    fun boostAllowed(a: BassAssessment): Boolean = a.valid && a.present && !a.heavy

    fun maxAbsGain(): Float = max(0f, MAX_GAIN_DB)
}
