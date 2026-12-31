package com.sonicsphere.core.stage

import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.FilterType
import com.sonicsphere.core.smart.AnalysisMetrics
import java.io.InputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v0.34 — music understanding layer (heuristic DSP, no ML, no source separation).
 *
 * It completes the v0.30 real-time analysis with an explicit musical ROLE (introduction, verse,
 * pre-chorus, chorus, bridge, instrumental, transition, build, drop, climax, outro, UNKNOWN),
 * density / rhythm / ambience changes and content estimates (voice, bass, percussion, synth,
 * melodic, atmospheric, rhythmic) each carrying a confidence and, when the evidence is too weak,
 * UNKNOWN (present = false, reliable = false). Nothing here separates instruments: the classes
 * are band/transient heuristics, documented as such in docs/MUSIC_INTELLIGENCE_V034.md.
 */
enum class MusicalRoleV034(val label: String) {
    UNKNOWN("indéterminé"),
    INTRO("introduction"),
    VERSE("couplet"),
    PRECHORUS("pré-refrain"),
    CHORUS("refrain"),
    BRIDGE("pont"),
    INSTRUMENTAL("passage instrumental"),
    TRANSITION("transition"),
    BUILD("montée"),
    DROP("drop"),
    CLIMAX("climax"),
    OUTRO("outro"),
}

enum class ContentKindV034(val label: String) {
    VOICE("voix"),
    BASS("basses"),
    PERCUSSION("percussions"),
    SYNTH("synthétiseurs"),
    MELODIC("instruments mélodiques"),
    ATMOSPHERIC("éléments atmosphériques"),
    RHYTHMIC("éléments rythmiques"),
}

/** One content estimate. [present] = estimated presence; [known] = evidence sufficient. */
data class ContentEstimateV034(
    val kind: ContentKindV034,
    val present: Boolean,
    val confidence: Float,
    val reliable: Boolean,
    val basis: String,
)

data class UnderstandingV034(
    val role: MusicalRoleV034 = MusicalRoleV034.UNKNOWN,
    val roleLabel: String = MusicalRoleV034.UNKNOWN.label,
    val roleConfidence: Float = 0f,
    /** −1..1: density is falling / stable / rising (fast vs slow memory). */
    val densityChange: Float = 0f,
    /** −1..1: rhythm/tempo is changing. */
    val rhythmChange: Float = 0f,
    /** −1..1: ambience (brightness, width) is changing. */
    val ambienceChange: Float = 0f,
    val densityLevel: Float = 0f,
    val voicePresence: Float = 0f,
    val bassPresence: Float = 0f,
    val content: List<ContentEstimateV034> = emptyList(),
    val unknownContent: Int = 0,
    val notes: String = "",
) {
    fun contentOf(kind: ContentKindV034): ContentEstimateV034? = content.firstOrNull { it.kind == kind }
}

class MusicUnderstandingV034 {
    companion object {
        const val FAST_TAU_S = 1.0f
        const val SLOW_TAU_S = 5.0f
        const val MIN_DENSITY_CHANGE = 0.08f
        const val MIN_RHYTHM_CHANGE = 0.10f
        const val MIN_AMBIENCE_CHANGE = 0.08f
    }

    var last: UnderstandingV034 = UnderstandingV034(); private set
    private var lastUpdateMs = Long.MIN_VALUE
    private var fastDensity = 0f; private var slowDensity = 0f
    private var fastBright = 0f; private var slowBright = 0f
    private var fastWidth = 0f; private var slowWidth = 0f
    private var tempoRef = 0f; private var tempoDev = 0f
    private var onsetFast = 0f; private var onsetSlow = 0f
    private var started = false

    fun reset() {
        last = UnderstandingV034(); lastUpdateMs = Long.MIN_VALUE
        fastDensity = 0f; slowDensity = 0f; fastBright = 0f; slowBright = 0f
        fastWidth = 0f; slowWidth = 0f; tempoRef = 0f; tempoDev = 0f; onsetFast = 0f; onsetSlow = 0f
        started = false
    }

    fun update(m: AnalysisMetrics, st: MusicStateV030, voiceAnchor: Boolean, nowMs: Long): UnderstandingV034 {
        val dtMs = if (lastUpdateMs == Long.MIN_VALUE) 50L else (nowMs - lastUpdateMs).coerceIn(1L, 500L)
        lastUpdateMs = nowMs
        val dtS = dtMs / 1000f
        val kF = (1f - kotlin.math.exp(-dtS / FAST_TAU_S))
        val kS = (1f - kotlin.math.exp(-dtS / SLOW_TAU_S))
        val usable = st.usable && !st.silence && m.valid && m.rmsDb > -70f
        val density = (st.density.coerceIn(0f, 1f) * 0.6f + (m.fluxAverage.coerceIn(0f, 2f) / 2f) * 0.4f).coerceIn(0f, 1f)
        val bright = (m.highRatio.coerceIn(0f, 1f) * 0.6f + (m.spectralCentroidHz / 6000f).coerceIn(0f, 1f) * 0.4f).coerceIn(0f, 1f)
        val width = (m.sideMidRatio.coerceIn(0f, 2f) / 2f).coerceIn(0f, 1f)
        val onset = (m.onsetRateHz.coerceIn(0f, 8f) / 8f).coerceIn(0f, 1f)
        if (!started || !usable) {
            fastDensity = density; slowDensity = density; fastBright = bright; slowBright = bright
            fastWidth = width; slowWidth = width; onsetFast = onset; onsetSlow = onset
            started = usable
        } else {
            fastDensity += (density - fastDensity) * kF; slowDensity += (density - slowDensity) * kS
            fastBright += (bright - fastBright) * kF; slowBright += (bright - slowBright) * kS
            fastWidth += (width - fastWidth) * kF; slowWidth += (width - slowWidth) * kS
            onsetFast += (onset - onsetFast) * kF; onsetSlow += (onset - onsetSlow) * kS
        }
        val densityChange = (fastDensity - slowDensity).coerceIn(-1f, 1f)
        val ambienceChange = ((fastBright - slowBright) * 0.9f + (fastWidth - slowWidth) * 0.7f).coerceIn(-1f, 1f)
        val tempo = m.tempoBpm
        val tempoConf = m.tempoConfidence.coerceIn(0f, 1f)
        var rhythmChange = ((onsetFast - onsetSlow) * 1.2f).coerceIn(-1f, 1f)
        if (tempo > 30f && tempoConf >= 0.35f) {
            if (tempoRef <= 0f) { tempoRef = tempo; tempoDev = 0f } else {
                val d = abs(tempo - tempoRef) / 140f
                tempoDev += (d.coerceIn(0f, 1f) - tempoDev) * kF
                if (tempoDev > 0.12f) tempoRef += (tempo - tempoRef) * 0.25f
                rhythmChange = max(rhythmChange, (tempoDev * 3.5f * tempoConf).coerceIn(0f, 1f))
            }
        }

        if (!usable) {
            val unk = ContentKindV034.entries.map { ContentEstimateV034(it, false, 0f, false, "signal insuffisant : indéterminé") }
            val r = UnderstandingV034(
                role = MusicalRoleV034.UNKNOWN, roleLabel = MusicalRoleV034.UNKNOWN.label, roleConfidence = 0f,
                content = unk, unknownContent = unk.size, notes = "signal insuffisant : classification UNKNOWN",
            )
            last = r
            return r
        }

        // Role from v0.30 section + v0.34 refinements (confidence preserved / never invented).
        val role = when (st.section) {
            MusicSectionV030.INTRO -> MusicalRoleV034.INTRO
            MusicSectionV030.VERSE, MusicSectionV030.VOCAL -> MusicalRoleV034.VERSE
            MusicSectionV030.PRECHORUS -> MusicalRoleV034.PRECHORUS
            MusicSectionV030.CHORUS -> MusicalRoleV034.CHORUS
            MusicSectionV030.BRIDGE -> MusicalRoleV034.BRIDGE
            MusicSectionV030.INSTRUMENTAL -> MusicalRoleV034.INSTRUMENTAL
            MusicSectionV030.BUILD -> MusicalRoleV034.BUILD
            MusicSectionV030.DROP -> MusicalRoleV034.DROP
            MusicSectionV030.CLIMAX -> MusicalRoleV034.CLIMAX
            MusicSectionV030.OUTRO -> MusicalRoleV034.OUTRO
            MusicSectionV030.TRANSITION -> MusicalRoleV034.TRANSITION
            MusicSectionV030.BREAK -> MusicalRoleV034.BRIDGE
            MusicSectionV030.UNKNOWN -> MusicalRoleV034.UNKNOWN
        }
        val roleConf = if (role == MusicalRoleV034.UNKNOWN) 0f else st.sectionProbability.coerceIn(0f, 1f)

        // Content estimates (band heuristics, confidence explicit, no separation claimed).
        val voiceShare = m.voiceBandRatio.coerceIn(0f, 1f)
        val voiceScore = m.voiceScore.coerceIn(0f, 1f)
        val subLow = (m.subBassRatio + m.lowRatio).coerceIn(0f, 1.5f)
        val high = m.highRatio.coerceIn(0f, 1f)
        val air = m.airRatio.coerceIn(0f, 1f)
        val perc = m.percussiveness.coerceIn(0f, 1f)
        val flux = (m.spectralFlux / 2f).coerceIn(0f, 1f)
        val voiceConf = (0.45f * voiceShare + 0.35f * voiceScore + (if (voiceAnchor || st.voicePresence > 0.42f) 0.20f else 0f)).coerceIn(0f, 1f)
        val voicePresent = voiceConf >= 0.42f || voiceAnchor || st.voicePresence > 0.42f
        val bassConf = ((subLow - 0.12f) / 0.45f).coerceIn(0f, 1f) * (0.6f + 0.4f * min(1f, st.bassPresence / 0.45f)).coerceIn(0f, 1f)
        val percConf = (0.55f * perc + 0.30f * flux + 0.15f * (st.rhythmicStability.coerceIn(0f, 1f))).coerceIn(0f, 1f)
        val rhythmicConf = (0.45f * percConf + 0.35f * m.tempoConfidence.coerceIn(0f, 1f) + 0.20f * st.rhythmicStability.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val atmosConf = (0.5f * air / 0.25f + 0.3f * high / 0.4f + 0.2f * (1f - density.coerceIn(0f, 1f))).coerceIn(0f, 1f)
        val inst = st.instruments
        val electronic = inst.electronic
        val synthConf = (if (electronic?.reliable == true) electronic.confidence else 0f).coerceIn(0f, 1f)
        val melodicConf = (0.35f * (1f - voiceConf) * (m.midRatio.coerceIn(0f, 1f)) + 0.35f * (m.presenceRatio.coerceIn(0f, 1f) / 0.35f).coerceIn(0f, 1f) + 0.30f * (if (electronic?.reliable == true) electronic.presence else 0f)).coerceIn(0f, 1f)
        val content = listOf(
            ContentEstimateV034(ContentKindV034.VOICE, voicePresent, voiceConf, voiceConf >= 0.40f, "bandes 300–3400 Hz + voiceScore + ancre directeur (pas de séparation)"),
            ContentEstimateV034(ContentKindV034.BASS, bassConf >= 0.30f, bassConf, bassConf >= 0.30f, "part d'énergie < 250 Hz (sub + low)"),
            ContentEstimateV034(ContentKindV034.PERCUSSION, percConf >= 0.40f, percConf, percConf >= 0.38f, "percussiveness + flux spectral"),
            ContentEstimateV034(ContentKindV034.SYNTH, synthConf >= 0.45f && electronic?.reliable == true, synthConf, electronic?.reliable == true && synthConf >= 0.45f, "indice électronique v0.30 seulement (sinon indéterminé)"),
            ContentEstimateV034(ContentKindV034.MELODIC, melodicConf >= 0.45f && melodicConf >= 0.38f, melodicConf, false, "estimation par bandes médium/présence : non fiable sans séparation"),
            ContentEstimateV034(ContentKindV034.ATMOSPHERIC, atmosConf >= 0.45f, atmosConf, atmosConf >= 0.42f, "air/aigu + faible densité"),
            ContentEstimateV034(ContentKindV034.RHYTHMIC, rhythmicConf >= 0.40f, rhythmicConf, m.tempoConfidence >= 0.35f || st.rhythmicStability >= 0.40f, "tempo + stabilité rythmique + onset"),
        )
        val r = UnderstandingV034(
            role = role, roleLabel = role.label, roleConfidence = roleConf,
            densityChange = if (abs(densityChange) >= MIN_DENSITY_CHANGE) densityChange else 0f,
            rhythmChange = if (abs(rhythmChange) >= MIN_RHYTHM_CHANGE) rhythmChange else 0f,
            ambienceChange = if (abs(ambienceChange) >= MIN_AMBIENCE_CHANGE) ambienceChange else 0f,
            densityLevel = density, voicePresence = voiceConf, bassPresence = bassConf,
            content = content, unknownContent = content.count { !it.reliable },
            notes = "heuristiques DSP par bandes/transitoires : aucune séparation de sources, classes non fiables marquées UNKNOWN",
        )
        last = r
        return r
    }
}

// =================================================================================================
// Offline pre-analysis (accessible PCM files, background thread, never the audio thread)
// =================================================================================================

/** One timed item of the v0.34 predictive timeline (indexed on the track position). */
data class TimelineEventV034(
    val atMs: Long,
    val durationMs: Long = 0L,
    /** SECTION, TRANSITION, CLIMAX, ENERGY, DENSITY, CONTENT, GESTURE, CUE. */
    val kind: String,
    val value: String,
    val confidence: Float,
    /** Suggested spatial command for the director (GENTLE_SWAY, EXPAND, GATHER, OPEN, ORBIT, SPIRAL, CONVERGE, SETTLE, DEPTH, …). */
    val spatialCommand: String = "",
    val params: String = "",
)

data class PredictiveTimelineV034(
    val trackKey: String,
    val durationMs: Long,
    val frameMs: Int,
    val events: List<TimelineEventV034>,
    val generator: String = "SonicSphere 0.34.0-alpha01 preanalysis-v034",
) {
    /** Next event of one of [kinds] strictly after [positionMs] within [withinMs] (or null). */
    fun nextEvent(positionMs: Long, withinMs: Long, vararg kinds: String): TimelineEventV034? =
        events.filter { it.atMs > positionMs && it.atMs - positionMs <= withinMs && (kinds.isEmpty() || it.kind in kinds) }
            .minByOrNull { it.atMs }

    /** Last event of [kind] at or before [positionMs]. */
    fun eventAt(positionMs: Long, kind: String): TimelineEventV034? =
        events.lastOrNull { it.kind == kind && it.atMs <= positionMs }

    /** Events in (positionMs, positionMs + horizonMs], sorted. */
    fun window(positionMs: Long, horizonMs: Long): List<TimelineEventV034> =
        events.filter { it.atMs > positionMs && it.atMs - positionMs <= horizonMs }.sortedBy { it.atMs }
}

/**
 * v0.34 — PCM pre-analyzer (250 ms hop, causal-free: it sees the whole file).
 *
 * Per frame it measures RMS, band energies (sub, bass, body, voice, high), onset flux, stereo
 * side share and correlation. Global percentiles build a relative energy scale, then a rule
 * engine labels each frame (intro, build, drop, chorus, instrumental, verse, break/bridge,
 * pre-chorus, climax, outro), smooths with a 5-frame median, merges short runs and emits a
 * [PredictiveTimelineV034]: sections, transitions (BUILD_UP / DROP / BREAK / RELEASE), climax,
 * energy rise/fall, density changes, content estimates, gesture suggestions and pre-drop cues
 * placed BEFORE the drop (so the director can prepare the scene).
 *
 * Limits: heuristic energy/band analysis. No instrument recognition, no lyric/vocal analysis,
 * no tempo-accurate beat grid; confidence values are margins, not calibrated probabilities.
 */
class PcmPreanalyzerV034 {
    companion object {
        const val FRAME_MS = 250
        const val MAX_ANALYSIS_MS = 600_000L
        const val DROP_JUMP_DB = 4.5
        const val BUILD_SLOPE_DB_S = 1.6
        const val FALL_SLOPE_DB_S = -2.2
        const val VOICE_FRAME_RATIO = 0.36
        const val MAX_EVENTS = SpatialScoreV030.MAX_EVENTS
        const val CUE_LEAD_MS = 1000L
        const val MIN_SEGMENT_FRAMES = 4
        const val MEDIAN_WINDOW = 5
    }

    private data class Frame(
        var rmsDb: Double, var sub: Double, var bass: Double, var body: Double, var voice: Double, var high: Double,
        var flux: Double, var sidePct: Double, var corr: Double, var crestDb: Double, var silence: Boolean = false,
    )

    private data class Segment(val startFrame: Int, val endFrame: Int, val role: MusicalRoleV034, val conf: Float, val params: String)

    fun analyzePcm(l: FloatArray, r: FloatArray, sampleRate: Int, trackKey: String, maxEvents: Int = MAX_EVENTS): Pair<PredictiveTimelineV034, SpatialScoreV030> {
        val n = min(l.size, r.size).coerceAtMost((sampleRate.toLong() * MAX_ANALYSIS_MS / 1000L).toInt())
        if (n <= 0) return emptyTimeline(trackKey, sampleRate)
        val hop = max(1, sampleRate * FRAME_MS / 1000)
        val nFrames = n / hop
        val frames = ArrayList<Frame>(nFrames)
        // Band filters (24 dB/oct-ish cascades) processed in one pass over the signal.
        val fCount = 10
        val hl = Array(fCount) { Biquad() }; val hr = Array(fCount) { Biquad() }
        fun setF(idx: Int, type: FilterType, hz: Float) { hl[idx].set(type, sampleRate, hz); hr[idx].set(type, sampleRate, hz) }
        setF(0, FilterType.HIGHPASS, 20f); setF(1, FilterType.LOWPASS, 80f)    // sub
        setF(2, FilterType.HIGHPASS, 80f); setF(3, FilterType.LOWPASS, 180f)   // bass
        setF(4, FilterType.HIGHPASS, 180f); setF(5, FilterType.LOWPASS, 1400f) // body
        setF(6, FilterType.HIGHPASS, 300f); setF(7, FilterType.LOWPASS, 3400f) // voice
        setF(8, FilterType.HIGHPASS, 4000f); setF(9, FilterType.LOWPASS, 10000f) // high
        val envLp = Biquad(); envLp.set(FilterType.LOWPASS, sampleRate, 900f); var prevEnv = 0.0
        for (f in 0 until nFrames) {
            val from = f * hop; val to = from + hop
            var tl = 0.0; var tr = 0.0; var lr = 0.0; var side2 = 0.0; var peak = 0.0
            var pSub = 0.0; var pBass = 0.0; var pBody = 0.0; var pVoice = 0.0; var pHigh = 0.0; var flux = 0.0
            for (i in from until to) {
                val a = if (l[i].isFinite()) l[i] else 0f; val b = if (r[i].isFinite()) r[i] else 0f
                val da = a.toDouble(); val db = b.toDouble()
                tl += da * da; tr += db * db; lr += da * db
                val sd = (da - db) * 0.5; side2 += sd * sd
                val pa = abs(da); val pb = abs(db); if (pa > peak) peak = pa; if (pb > peak) peak = pb
                val sub = hl[1].process(hl[0].process(a)); val subR = hr[1].process(hr[0].process(b))
                val bs = hl[3].process(hl[2].process(a)); val bsR = hr[3].process(hr[2].process(b))
                val bd = hl[5].process(hl[4].process(a)); val bdR = hr[5].process(hr[4].process(b))
                val vc = hl[7].process(hl[6].process(a)); val vcR = hr[7].process(hr[6].process(b))
                val hi = hl[9].process(hl[8].process(a)); val hiR = hr[9].process(hr[8].process(b))
                pSub += sub.toDouble() * sub + subR.toDouble() * subR
                pBass += bs.toDouble() * bs + bsR.toDouble() * bsR
                pBody += bd.toDouble() * bd + bdR.toDouble() * bdR
                pVoice += vc.toDouble() * vc + vcR.toDouble() * vcR
                pHigh += hi.toDouble() * hi + hiR.toDouble() * hiR
                val e = abs(envLp.process((a + b) * 0.5f)).toDouble()
                val d = e - prevEnv; if (d > 0) flux += d
                prevEnv = e
            }
            val m = 2.0 * hop
            val tot = tl + tr
            val rms = sqrt(tot / m)
            val cre = if (rms > 1e-9) peak / rms else 0.0
            val corr = if (tl > 1e-15 && tr > 1e-15) (lr / sqrt(tl * tr)).coerceIn(-1.0, 1.0) else 1.0
            frames += Frame(
                rmsDb = 20.0 * kotlin.math.log10(rms + 1e-9), sub = pSub / m, bass = pBass / m, body = pBody / m,
                voice = pVoice / m, high = pHigh / m, flux = flux / hop, sidePct = if (tot > 1e-15) 100.0 * side2 / (tot / 2.0 + side2 + 1e-18) else 0.0,
                corr = corr, crestDb = 20.0 * kotlin.math.log10(cre + 1e-9), silence = rms < 3e-5,
            )
        }
        // Global percentile energy scale.
        val rmsList = frames.filter { !it.silence }.map { it.rmsDb }.sorted()
        if (rmsList.isEmpty()) return emptyTimeline(trackKey, sampleRate)
        fun pct(q: Double): Double = rmsList[((rmsList.size - 1) * q).coerceIn(0.0, (rmsList.size - 1).toDouble()).toInt()]
        val p10 = pct(0.10); val p25 = pct(0.25); val p40 = pct(0.40); val p45 = pct(0.45); val p50 = pct(0.50); val p65 = pct(0.65); val p70 = pct(0.70); val p75 = pct(0.75); val p85 = pct(0.85); val p90 = pct(0.90)
        val totalSec = n.toDouble() / sampleRate
        val framesPerSec = 1000.0 / FRAME_MS

        // Raw per-frame labels.
        val raw = arrayOfNulls<MusicalRoleV034>(nFrames)
        val rawConf = FloatArray(nFrames)
        val voiceFrac = BooleanArray(nFrames)
        val density = DoubleArray(nFrames)
        for (f in 0 until nFrames) {
            val fr = frames[f]
            val tot = fr.sub + fr.bass + fr.body + fr.voice + fr.high + 1e-18
            val vShare = fr.voice / tot
            val onsetDensity = (fr.flux * 40.0).coerceIn(0.0, 1.0)
            density[f] = (onsetDensity * 0.5 + (fr.high / tot).coerceIn(0.0, 1.0) * 0.5)
            voiceFrac[f] = vShare >= VOICE_FRAME_RATIO && !fr.silence
            val tS = f.toDouble() / framesPerSec
            // energy slope over ±1 s (4 frames).
            val a = frames[(f - 4).coerceAtLeast(0)].rmsDb; val b = frames[(f + 4).coerceAtMost(nFrames - 1)].rmsDb
            val span = ((f + 4).coerceAtMost(nFrames - 1) - (f - 4).coerceAtLeast(0)).coerceAtLeast(1) / framesPerSec
            val slope = (b - a) / span
            // jump: energy over the last 0.75 s compared with the previous 1.5 s.
            val prev = (f - 9).coerceAtLeast(0)..(f - 3).coerceAtLeast(0)
            val prevAvg = prev.map { frames[it].rmsDb }.average()
            val jump = fr.rmsDb - prevAvg
            val loud = fr.rmsDb >= p65
            val veryLoud = fr.rmsDb >= p85
            val quiet = fr.rmsDb <= p40
            val endStart = totalSec - 4.5
            raw[f] = when {
                fr.silence -> null
                tS < min(6.0, totalSec * 0.12) && fr.rmsDb <= p50 + 1 && !voiceFrac[f] -> MusicalRoleV034.INTRO
                tS >= endStart && fr.rmsDb <= p50 && slope < 0.5 -> MusicalRoleV034.OUTRO
                jump >= DROP_JUMP_DB && fr.rmsDb >= p70 && f >= 12 -> MusicalRoleV034.DROP
                slope <= FALL_SLOPE_DB_S && f >= 8 && tS < endStart -> MusicalRoleV034.BRIDGE
                slope >= BUILD_SLOPE_DB_S && fr.rmsDb < p85 && f >= 8 && tS < endStart -> MusicalRoleV034.BUILD
                quiet && !voiceFrac[f] && f >= 8 && tS < endStart -> MusicalRoleV034.INSTRUMENTAL
                quiet && voiceFrac[f] && f >= 8 && tS < endStart -> MusicalRoleV034.BRIDGE
                veryLoud && (density[f] > 0.35 || fr.crestDb > 9.0) && fr.rmsDb >= p90 && tS > totalSec * 0.45 -> MusicalRoleV034.CLIMAX
                loud && voiceFrac[f] -> MusicalRoleV034.CHORUS
                loud && !voiceFrac[f] && tS < endStart -> MusicalRoleV034.INSTRUMENTAL
                voiceFrac[f] -> if (slope > 0.8 && fr.rmsDb > p50) MusicalRoleV034.PRECHORUS else if (tS > totalSec * 0.5 && fr.rmsDb <= p45) MusicalRoleV034.BRIDGE else MusicalRoleV034.VERSE
                else -> if (fr.rmsDb > p50) MusicalRoleV034.INSTRUMENTAL else MusicalRoleV034.VERSE
            }
            rawConf[f] = when (raw[f]) {
                MusicalRoleV034.DROP -> ((jump - DROP_JUMP_DB) / 8.0 + 0.55).coerceIn(0.45, 0.95).toFloat()
                MusicalRoleV034.BUILD -> ((slope - BUILD_SLOPE_DB_S) / 5.0 + 0.5).coerceIn(0.40, 0.90).toFloat()
                MusicalRoleV034.CHORUS -> (0.45 + 0.35 * ((fr.rmsDb - p50) / (p90 - p50 + 1e-9)).coerceIn(0.0, 1.0)).toFloat()
                MusicalRoleV034.CLIMAX -> 0.7f
                MusicalRoleV034.BRIDGE -> 0.5f
                MusicalRoleV034.INSTRUMENTAL -> 0.55f
                MusicalRoleV034.VERSE -> 0.55f
                MusicalRoleV034.INTRO -> 0.7f
                MusicalRoleV034.OUTRO -> 0.65f
                MusicalRoleV034.PRECHORUS -> 0.5f
                else -> 0.3f
            }
        }
        // Median smoothing over the label ids (silence = UNKNOWN stays UNKNOWN only if all unknown).
        val ids = IntArray(nFrames) { raw[it]?.ordinal ?: -1 }
        val smoothed = arrayOfNulls<MusicalRoleV034>(nFrames)
        val half = MEDIAN_WINDOW / 2
        for (f in 0 until nFrames) {
            val vals = ArrayList<Int>(MEDIAN_WINDOW)
            for (k in -half..half) { val j = (f + k).coerceIn(0, nFrames - 1); if (ids[j] >= 0) vals.add(ids[j]) }
            if (vals.isNotEmpty()) {
                vals.sort()
                smoothed[f] = MusicalRoleV034.entries[vals[vals.size / 2]]
            }
        }
        // Merge into segments; absorb runs shorter than MIN_SEGMENT_FRAMES.
        val segments = ArrayList<Segment>()
        var s = 0
        while (s < nFrames) {
            val r0 = smoothed[s]
            var e = s
            while (e + 1 < nFrames && smoothed[e + 1] == r0) e++
            if (r0 != null) {
                val conf = (s..e).map { rawConf[it].toDouble() }.average().toFloat()
                segments += Segment(s, e, r0, conf, "")
            }
            s = e + 1
        }
        // Absorb short segments into the previous segment (or next when first).
        var changed = true
        while (changed && segments.size > 1) {
            changed = false
            var i = 0
            while (i < segments.size) {
                val seg = segments[i]
                if (seg.endFrame - seg.startFrame + 1 < MIN_SEGMENT_FRAMES) {
                    val targetIdx = if (i > 0) i - 1 else 1
                    val a = segments[targetIdx]; val b = seg
                    val lo = min(a.startFrame, b.startFrame); val hi = max(a.endFrame, b.endFrame)
                    val role = if (a.endFrame - a.startFrame >= b.endFrame - b.startFrame) a.role else b.role
                    val merged = Segment(lo, hi, role, max(a.conf, b.conf), "")
                    segments[min(i, targetIdx)] = merged
                    segments.removeAt(max(i, targetIdx))
                    changed = true
                    break
                }
                i++
            }
        }

        // Build events.
        val events = ArrayList<TimelineEventV034>()
        fun add(atMs: Long, durMs: Long, kind: String, value: String, conf: Float, cmd: String = "", params: String = "") {
            if (events.size >= maxEvents) return
            events += TimelineEventV034(max(0L, atMs), max(0L, durMs), kind, value, conf.coerceIn(0f, 1f), cmd, params)
        }
        val fMs = FRAME_MS.toLong()
        var lastCmd = ""
        for ((idx, seg) in segments.withIndex()) {
            val at = seg.startFrame * fMs
            val dur = (seg.endFrame - seg.startFrame + 1) * fMs
            val role = seg.role
            val range = seg.startFrame..seg.endFrame
            val stat = frameStats(frames, range)
            val cmd = SpatialCommandsV034.spatialCommandFor(role)
            add(at, dur, "SECTION", role.name, seg.conf, cmd, "label=${role.label}")
            if (cmd != lastCmd) {
                add(at, dur, "GESTURE", SpatialCommandsV034.commandToGesture(cmd), (seg.conf * 0.9f).coerceIn(0.3f, 0.85f), cmd, "role=${role.name}")
                lastCmd = cmd
            }
            // Transitions.
            when (role) {
                MusicalRoleV034.BUILD -> {
                    add(at, dur, "TRANSITION", "BUILD_UP", seg.conf, "GATHER", "role=BUILD")
                    add(at, dur, "ENERGY", "RISE", seg.conf, "EXPAND", "slopeDbPerS=${"%.1f".format(Locale.ROOT, stat.slope)}")
                }
                MusicalRoleV034.DROP -> {
                    add(at, dur, "TRANSITION", "DROP", seg.conf, "OPEN", "role=DROP")
                    add((at - CUE_LEAD_MS).coerceAtLeast(0L), 0L, "CUE", "ANTICIPATE_DROP", seg.conf, "OPEN", "targetAtMs=$at")
                    add(at, dur, "CLIMAX", "DROP_OPEN", seg.conf, "OPEN_ALTERNATE", "")
                }
                MusicalRoleV034.CLIMAX -> add(at, dur, "CLIMAX", "CLIMAX", seg.conf, "DIVERGE_DEEP", "density=${"%.2f".format(Locale.ROOT, stat.density)}")
                MusicalRoleV034.BRIDGE -> if (idx > 0 && segments[idx - 1].role != MusicalRoleV034.BRIDGE) {
                    add(at, dur, "TRANSITION", "BREAK", seg.conf, "CONVERGE", "role=BRIDGE")
                    add(at, dur, "ENERGY", "FALL", seg.conf, "CONVERGE", "")
                }
                MusicalRoleV034.OUTRO -> add(at, dur, "TRANSITION", "RELEASE", seg.conf, "SETTLE", "role=OUTRO")
                MusicalRoleV034.INSTRUMENTAL -> add(at, dur, "DENSITY", "OPEN", seg.conf, "ORBIT", "instrumental=true")
                MusicalRoleV034.CHORUS -> add(at, dur, "DENSITY", "HIGH", seg.conf, "WIDE", "voice=${"%.2f".format(Locale.ROOT, stat.voiceShare)}")
                MusicalRoleV034.PRECHORUS -> add(at, dur, "ENERGY", "RISE", seg.conf * 0.9f, "EXPAND", "role=PRECHORUS")
                else -> {}
            }
            // Content estimates per segment (band heuristics, explicit confidence).
            add(at, dur, "CONTENT", "VOICE", stat.voiceConf, "", "present=${stat.voicePresent};share=${"%.2f".format(Locale.ROOT, stat.voiceShare)}")
            add(at, dur, "CONTENT", "BASS", stat.bassConf, "", "present=${stat.bassConf >= 0.4f};share=${"%.2f".format(Locale.ROOT, stat.bassShare)}")
            add(at, dur, "CONTENT", "PERCUSSION", stat.percConf, "", "present=${stat.percConf >= 0.4f};density=${"%.2f".format(Locale.ROOT, stat.density)}")
            add(at, dur, "CONTENT", "ATMOSPHERIC", stat.atmosConf, "", "present=${stat.atmosConf >= 0.45f}")
            add(at, dur, "CONTENT", "MELODIC", stat.melodicConf, "", "present=${stat.melodicConf >= 0.5f};reliable=false")
            add(at, dur, "CONTENT", "SYNTH", 0f, "", "present=false;reliable=false;unknown=true")
            add(at, dur, "CONTENT", "RHYTHMIC", stat.rhythmicConf, "", "present=${stat.rhythmicConf >= 0.4f}")
        }
        events.sortBy { it.atMs }
        val timeline = PredictiveTimelineV034(trackKey, n.toLong() * 1000L / sampleRate, FRAME_MS, events)
        val score = timelineToScore(timeline, maxEvents)
        return timeline to score
    }

    private data class FrameStats(
        val slope: Double, val density: Double, val voiceShare: Double, val bassShare: Double,
        val voicePresent: Boolean, val voiceConf: Float, val bassConf: Float, val percConf: Float,
        val atmosConf: Float, val melodicConf: Float, val rhythmicConf: Float, val sidePct: Double,
    )

    private fun frameStats(frames: List<Frame>, range: IntRange): FrameStats {
        val r0 = range.first; val r1 = range.last
        val sub = r0..r1
        var tot = 0.0; var voice = 0.0; var bass = 0.0; var high = 0.0; var body = 0.0; var flux = 0.0; var side = 0.0; var sil = 0
        for (i in sub) {
            val f = frames[i]
            val t = f.sub + f.bass + f.body + f.voice + f.high + 1e-18
            tot += t; voice += f.voice; bass += f.sub + f.bass; high += f.high; body += f.body; flux += f.flux; side += f.sidePct
            if (f.silence) sil++
        }
        val cnt = (r1 - r0 + 1).coerceAtLeast(1)
        val vShare = (voice / (tot + 1e-18)).coerceIn(0.0, 1.0)
        val bShare = (bass / (tot + 1e-18)).coerceIn(0.0, 1.0)
        val hShare = (high / (tot + 1e-18)).coerceIn(0.0, 1.0)
        val fluxAvg = flux / cnt
        val dense = (fluxAvg * 40.0).coerceIn(0.0, 1.0) * 0.6 + hShare * 0.4
        val span = (cnt / (1000.0 / FRAME_MS)).coerceAtLeast(0.25)
        val slope = (frames[r1].rmsDb - frames[r0].rmsDb) / span
        val voiceConf = (vShare / 0.55).coerceIn(0.0, 1.0).toFloat()
        return FrameStats(
            slope = slope, density = dense, voiceShare = vShare, bassShare = bShare,
            voicePresent = vShare >= VOICE_FRAME_RATIO,
            voiceConf = voiceConf,
            bassConf = ((bShare - 0.15) / 0.35).coerceIn(0.0, 1.0).toFloat(),
            percConf = (dense * 0.7 + (if (slope > 0.5) 0.1 else 0.0)).coerceIn(0.0, 1.0).toFloat(),
            atmosConf = (hShare / 0.35 + (1.0 - dense) * 0.25).coerceIn(0.0, 1.0).toFloat(),
            melodicConf = ((body / (tot + 1e-18)) * 1.3 * (1.0 - vShare * 0.5)).coerceIn(0.0, 1.0).toFloat(),
            rhythmicConf = (dense * 0.65 + (if (fluxAvg > 0.04) 0.25 else 0.0)).coerceIn(0.0, 1.0).toFloat(),
            sidePct = side / cnt,
        )
    }

    private fun timelineToScore(tl: PredictiveTimelineV034, maxEvents: Int): SpatialScoreV030 {
        val events = ArrayList<ScoreEventV030>()
        var confSum = 0.0; var confN = 0
        for (e in tl.events) {
            if (events.size >= maxEvents) break
            val type = when (e.kind) {
                "SECTION" -> "SECTION"
                "TRANSITION" -> "TRANSITION"
                "CLIMAX" -> "CLIMAX"
                "ENERGY" -> "ENERGY"
                "DENSITY" -> "DENSITY"
                "CONTENT" -> "INSTRUMENT"
                "GESTURE" -> "GESTURE"
                "CUE" -> "CUE"
                else -> continue
            }
            val params = buildString {
                append("cmd=").append(e.spatialCommand.ifEmpty { "NONE" })
                if (e.params.isNotEmpty()) append(';').append(e.params)
            }
            events += ScoreEventV030(e.atMs, type, e.value, e.confidence, e.durationMs, "preanalysis-v034", params)
            confSum += e.confidence; confN++
        }
        return SpatialScoreV030(
            formatVersion = 2, trackKey = tl.trackKey, durationMs = tl.durationMs, source = "preanalysis-v034",
            confidence = if (confN > 0) (confSum / confN).coerceIn(0.0, 1.0).toFloat() else 0f,
            events = events, createdAtMs = 0L, generator = tl.generator,
        )
    }

    private fun emptyTimeline(trackKey: String, sampleRate: Int): Pair<PredictiveTimelineV034, SpatialScoreV030> {
        val tl = PredictiveTimelineV034(trackKey, 0L, FRAME_MS, emptyList())
        return tl to timelineToScore(tl, MAX_EVENTS)
    }

}

object SpatialCommandsV034 {
        fun spatialCommandFor(role: MusicalRoleV034): String = when (role) {
            MusicalRoleV034.INTRO -> "SETTLE"
            MusicalRoleV034.VERSE -> "GENTLE_SWAY"
            MusicalRoleV034.PRECHORUS -> "EXPAND"
            MusicalRoleV034.CHORUS -> "WIDE"
            MusicalRoleV034.BRIDGE -> "CONVERGE"
            MusicalRoleV034.INSTRUMENTAL -> "ORBIT"
            MusicalRoleV034.TRANSITION -> "SWEEP"
            MusicalRoleV034.BUILD -> "GATHER"
            MusicalRoleV034.DROP -> "OPEN"
            MusicalRoleV034.CLIMAX -> "DIVERGE_DEEP"
            MusicalRoleV034.OUTRO -> "SETTLE"
            else -> "NONE"
        }
        fun commandToGesture(cmd: String): String = when (cmd) {
            "SETTLE" -> "HOLD"
            "GENTLE_SWAY" -> "ARC"
            "EXPAND" -> "DIVERGE"
            "WIDE" -> "DISPERSION"
            "CONVERGE" -> "CONVERGE"
            "ORBIT" -> "ORBIT_FULL"
            "SWEEP" -> "SWEEP"
            "GATHER" -> "GATHER"
            "OPEN" -> "OPEN_ALTERNATE"
            "DIVERGE_DEEP" -> "DIVERGE"
            else -> "ARC"
        }
}

/** v0.34 — WAV/PCM pre-analysis entry point. Never runs on the audio thread. */
object SpatialScoreAnalyzerV034 {
    const val MAX_PREANALYSIS_MS = PcmPreanalyzerV034.MAX_ANALYSIS_MS

    fun analyzeWav(input: InputStream, trackKey: String, maxEvents: Int = SpatialScoreV030.MAX_EVENTS): Pair<PredictiveTimelineV034, SpatialScoreV030>? {
        val reader = WavStreamV030.Reader(input)
        if (!reader.open()) return null
        val sr = reader.info.sampleRate
        val maxFrames = (sr.toLong() * MAX_PREANALYSIS_MS / 1000L).toInt()
        val l = FloatArray(maxFrames); val r = FloatArray(maxFrames)
        var total = 0
        val chunk = 8192
        val tl = FloatArray(chunk); val tr = FloatArray(chunk)
        while (total < maxFrames) {
            val want = min(chunk, maxFrames - total)
            val got = reader.readFrames(tl, tr, 0, want)
            if (got <= 0) break
            System.arraycopy(tl, 0, l, total, got); System.arraycopy(tr, 0, r, total, got)
            total += got
        }
        if (total <= 0) return null
        return PcmPreanalyzerV034().analyzePcm(l.copyOf(total), r.copyOf(total), sr, trackKey, maxEvents)
    }

    fun analyzePcm(l: FloatArray, r: FloatArray, sampleRate: Int, trackKey: String, maxEvents: Int = SpatialScoreV030.MAX_EVENTS): Pair<PredictiveTimelineV034, SpatialScoreV030> =
        PcmPreanalyzerV034().analyzePcm(l, r, sampleRate, trackKey, maxEvents)
}
