package com.sonicsphere.core.engine

import com.sonicsphere.core.dsp.AdaptiveBass
import com.sonicsphere.core.dsp.AdaptiveDynamics
import com.sonicsphere.core.dsp.BassEnhancer
import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.Compressor
import com.sonicsphere.core.dsp.CrossfeedUnit
import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.dsp.EqBank
import com.sonicsphere.core.dsp.Fft
import com.sonicsphere.core.dsp.FilterType
import com.sonicsphere.core.dsp.HaasUnit
import com.sonicsphere.core.dsp.Limiter
import com.sonicsphere.core.dsp.LoudnessBalance
import com.sonicsphere.core.dsp.LoudnessMode
import com.sonicsphere.core.dsp.LoudnessNormalizer
import com.sonicsphere.core.dsp.LoudnessSettings
import com.sonicsphere.core.dsp.ReverbUnit
import com.sonicsphere.core.dsp.Widener
import com.sonicsphere.core.spatial.AmbisonicsUnit
import com.sonicsphere.core.spatial.ImmersiveUnit
import com.sonicsphere.core.spatial.OrbitTrajectory
import com.sonicsphere.core.spatial.SpatialPose
import com.sonicsphere.core.spatial.SpatialUnit
import java.util.Arrays
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Visual description of one active spatial producer, read by the visualizer. */
class LayerVis {
    @Volatile var type: EffectType = EffectType.SPATIAL_3D
    @Volatile var mix: Float = 0f
    @Volatile var azimuthRad: Float = 0f
    @Volatile var elevation: Float = 0f
    @Volatile var distance: Float = 0f
}

/** Live telemetry written by the audio thread, read by the UI and the diagnostics screen. */
class EngineTelemetry {
    @Volatile var inPeak: Float = 0f
    @Volatile var outPeak: Float = 0f
    @Volatile var outRms: Float = 0f
    @Volatile var limiterGrDb: Float = 0f
    @Volatile var compressorGrDb: Float = 0f
    @Volatile var correlation: Float = 1f
    @Volatile var lastBlockNanos: Long = 0
    @Volatile var avgBlockNanos: Float = 0f
    @Volatile var blocks: Long = 0
    @Volatile var timeSec: Float = 0f
    @Volatile var bypassBlend: Float = 0f
    @Volatile var clippingInput: Boolean = false
    /** Gain currently applied by the optional loudness-matched A/B mode (1.0 when off). */
    @Volatile var loudnessMatchGain: Float = 1f
    /** Current loudness-normalisation gain in dB (0 when OFF). */
    @Volatile var loudnessGainDb: Float = 0f
    /** Current independent software-volume gain in dB (0 dB = 100 %, -120 dB = mute). */
    @Volatile var volumeGainDb: Float = 0f
    /** Latest integrated loudness measured on the pre-DSP input (NaN until enough audio). */
    @Volatile var measuredLufs: Float = Float.NaN
    /** Latest measured peak of the pre-DSP input in dBFS. */
    @Volatile var measuredPeakDb: Float = -120f
    /** Origin of the normalisation estimate: "measured", "metadata", "cache" or "". */
    @Volatile var normalizationSource: String = ""
    /** True when the bypassed (A) signal currently goes through the safety limiter. */
    @Volatile var bypassThroughLimiter: Boolean = false
    /** Number of 400 ms EBU blocks measured since the last reset (0 when OFF). */
    @Volatile var loudnessBlocks: Long = 0L
}

// ---------------------------------------------------------------------------
// Compiled plan: immutable, built on the control thread from EngineParams.
// ---------------------------------------------------------------------------

internal data class SpatialPlan(
    val slot: Int,
    val type: EffectType,
    val mix: Float,
    val gain: Float,
    val moving: Boolean,
    val speedHz: Float,
    val radius: Float,
    val depth: Float,
    val elevationAmount: Float,
    val baseDistance: Float,
    val focus: Float,
    val stereoKeep: Float,
    val hrtf: Float,
    val phaseRad: Float,
    val wobble: Float,
    val rhythm: Float,
)

internal data class ImmersivePlan(val mix: Float, val gain: Float, val width: Float, val air: Float, val reflections: Float)
internal data class AmbisonicsPlan(val mix: Float, val gain: Float, val rotationSpeed: Float, val speakerAngle: Float, val binaural: Boolean)
internal data class ReverbPlan(val mix: Float, val gain: Float, val room: Float, val damping: Float, val width: Float, val preDelayMs: Float)
internal data class HaasPlan(val send: Float, val delayMs: Float)
internal data class WidenerPlan(val mix: Float, val gain: Float, val width: Float, val bassMonoHz: Float, val protectMono: Boolean)
internal data class CrossfeedPlan(val mix: Float, val gain: Float, val level: Float)
internal data class CompPlan(val mix: Float, val gain: Float, val threshold: Float, val ratio: Float, val attack: Float, val release: Float, val knee: Float, val makeup: Float)
internal data class NightPlan(val mix: Float, val gain: Float, val amount: Float)
internal data class LoudPlan(val mix: Float, val gain: Float, val target: Float, val maxBoost: Float)
internal data class AdaptPlan(val amount: Float, val maxBoost: Float)
internal data class AdaptBassPlan(val mix: Float, val maxBoost: Float, val targetShare: Float)

internal class CompiledPlan(
    val bypass: Boolean,
    val masterGain: Float,
    val limiterCeiling: Float,
    val limiterReleaseMs: Float,
    val eqActive: Boolean,
    val eqGains: FloatArray,
    val bassActive: Boolean,
    val bassBoostDb: Float,
    val bassHarmonics: Float,
    val toneActive: Boolean,
    val toneGains: FloatArray,
    val spatial: List<SpatialPlan>,
    val immersive: ImmersivePlan?,
    val ambisonics: AmbisonicsPlan?,
    val reverb: ReverbPlan?,
    val haas: HaasPlan?,
    val widener: WidenerPlan?,
    val crossfeed: CrossfeedPlan?,
    val compressor: CompPlan?,
    val night: NightPlan?,
    val loudness: LoudPlan?,
    val adaptive: AdaptPlan?,
    val adaptiveBass: AdaptBassPlan?,
    val activeTypes: List<EffectType>,
    val loudnessMatch: Boolean,
) {
    companion object {
        fun silent(): CompiledPlan = CompiledPlan(
            bypass = false, masterGain = 1f, limiterCeiling = 0.97f, limiterReleaseMs = 140f,
            eqActive = false, eqGains = FloatArray(10), bassActive = false, bassBoostDb = 0f, bassHarmonics = 0f,
            toneActive = false, toneGains = FloatArray(8), spatial = emptyList(), immersive = null, ambisonics = null,
            reverb = null, haas = null, widener = null, crossfeed = null, compressor = null, night = null,
            loudness = null, adaptive = null, adaptiveBass = null, activeTypes = emptyList(), loudnessMatch = false,
        )
    }
}

/**
 * Real-time DSP graph and renderer.
 *
 * Threading contract:
 *  - [setParams] is called from the control thread only. It compiles an
 *    immutable [CompiledPlan] (allocation allowed there).
 *  - [render] is called from the audio thread only. It never allocates, never
 *    locks, never performs I/O. Control changes are picked up at block
 *    boundaries and applied through smoothed parameters.
 */
class EngineCore(val sampleRate: Int, val maxFrames: Int = 2048) {

    companion object {
        const val MAX_SPATIAL = 4
        const val SPECTRUM_BANDS = 48
        const val WAVE_POINTS = 256
        const val FFT_SIZE = 1024
        const val SUB_BLOCK = 64
        const val MAX_VIS = 6
    }

    val telemetry = EngineTelemetry()

    // --- Processing units (all preallocated) ---
    private val eq = EqBank(sampleRate)
    private val bass = BassEnhancer(sampleRate)
    private val adaptiveBass = AdaptiveBass()
    private val toneFreqs = floatArrayOf(180f, 250f, 2000f, 2800f, 3500f, 4000f, 6500f, 8500f)
    private val toneTypes = arrayOf(
        FilterType.LOWSHELF, FilterType.PEAK, FilterType.PEAK, FilterType.PEAK,
        FilterType.PEAK, FilterType.PEAK, FilterType.PEAK, FilterType.HIGHSHELF,
    )
    private val toneQ = floatArrayOf(0.7071f, 0.9f, 1f, 1.1f, 1f, 1f, 1.2f, 0.7071f)
    private val toneL = Array(8) { Biquad() }
    private val toneR = Array(8) { Biquad() }
    private val toneOn = BooleanArray(8)
    private var toneAny = false

    private val spatialUnits = Array(MAX_SPATIAL) { SpatialUnit(sampleRate) }
    private val immersive = ImmersiveUnit(sampleRate)
    private val ambisonics = AmbisonicsUnit(sampleRate)
    private val reverb = ReverbUnit(sampleRate)
    private val haas = HaasUnit(sampleRate)
    private val widener = Widener(sampleRate)
    private val crossfeed = CrossfeedUnit(sampleRate)
    private val compressor = Compressor()
    private val nightComp = Compressor()
    private val loudness = LoudnessBalance()
    private val adaptive = AdaptiveDynamics()
    private val limiter = Limiter(64, maxFrames)

    // --- Scratch buffers (maxFrames, no allocation in render) ---
    private val dryL = FloatArray(maxFrames)
    private val dryR = FloatArray(maxFrames)
    private val workL = FloatArray(maxFrames)
    private val workR = FloatArray(maxFrames)
    private val spInL = FloatArray(maxFrames)
    private val spInR = FloatArray(maxFrames)
    private val accL = FloatArray(maxFrames)
    private val accR = FloatArray(maxFrames)
    private val unitL = FloatArray(maxFrames)
    private val unitR = FloatArray(maxFrames)
    private val wetL = FloatArray(maxFrames)
    private val wetR = FloatArray(maxFrames)
    private val tmpL = FloatArray(maxFrames)
    private val tmpR = FloatArray(maxFrames)

    // --- Spectrum analysis ---
    private val fft = Fft(FFT_SIZE)
    private val fftWindow = Fft.hann(FFT_SIZE)
    private val fftIn = FloatArray(FFT_SIZE)
    private val fftRe = FloatArray(FFT_SIZE)
    private val fftIm = FloatArray(FFT_SIZE)
    private val fftPower = FloatArray(FFT_SIZE / 2 + 1)
    private val spectRing = FloatArray(FFT_SIZE)
    private var spectPos = 0
    // Decimated output waveform (one sample every ~60 frames = 800 Hz at 48 kHz).
    private val waveA = FloatArray(WAVE_POINTS)
    private val waveB = FloatArray(WAVE_POINTS)
    private val waveRing = FloatArray(WAVE_POINTS)
    private var wavePos = 0
    private var waveDecim = 0
    @Volatile private var wavePublished = 0
    @Volatile var waveSeq: Long = 0
        private set
    private val spectrumA = FloatArray(SPECTRUM_BANDS)
    private val spectrumB = FloatArray(SPECTRUM_BANDS)
    @Volatile private var spectrumPublished = 0
    @Volatile var spectrumSeq: Long = 0
        private set
    private val spectBandLo = IntArray(SPECTRUM_BANDS)
    private val spectBandHi = IntArray(SPECTRUM_BANDS)

    // --- Visual sources ---
    private val vis = Array(MAX_VIS) { LayerVis() }
    @Volatile private var visCount = 0
    /** When false (app in background), the FFT and waveform feeding the UI are skipped. */
    @Volatile var visualizerActive: Boolean = true

    // --- Loudness normalisation + independent software volume (v0.7.2) ---
    @Volatile private var normSettings: LoudnessSettings = LoudnessSettings()
    @Volatile private var normConfigRevision: Long = 0L
    private var lastNormConfigRevision: Long = -1L
    private var lastNormMode: LoudnessMode = LoudnessMode.OFF
    @Volatile private var normSeedLufs: Float = Float.NaN
    @Volatile private var normSeedPeak: Float = 0f
    @Volatile private var normSeedLabel: String = ""
    @Volatile private var normSeedRevision: Long = 0L
    private var lastNormSeedRevision: Long = -1L
    private val loudnessNorm = LoudnessNormalizer(sampleRate)
    private var smoothNormGain = 1f
    private var normGainCoeff = 0.001f
    private var lastNormTransitionMs = -1
    @Volatile private var volumeTargetGain = 1f
    private var smoothVolumeGain = 1f
    private val volumeGainCoeff = DspMath.smoothingCoeff(sampleRate, 30f)
    // Once the output stage ran while bypass is active, stay on the limited path until bypass is left
    // (avoids a 64-sample latency jump when volume returns to 100 % while bypass stays on).
    private var bypassOutputLatched = false

    // --- Control state ---
    @Volatile private var pendingPlan: CompiledPlan? = null
    private var plan: CompiledPlan = CompiledPlan.silent()
    @Volatile var beatPulse: Float = 0f
    // Head tracking offset (radians, applied on top of layer trajectories). Written by the control/sensor side only.
    @Volatile private var headYawRad: Float = 0f
    @Volatile private var headPitchShift: Float = 0f
    private var smoothMasterGain = 1f
    private var masterGainCoeff = 0.002f
    private var bypassBlend = 0f
    private var bypassCoeff = 0.02f
    // Short output fade (4 ms out, 4 ms in) around a processing-path change (mode/profile, bypass,
    // loudness-matched A/B). A new plan never starts on a discontinuous sample value: this removes
    // the clicks that an instant plan swap produced when effects are added or removed.
    // No allocation on the audio thread.
    private val swapFadeStep = 1f / (sampleRate * 0.004f).coerceAtLeast(32f)
    private var queuedPlan: CompiledPlan? = null
    private var fadeOutActive = false
    private var swapFade = 1f
    private var fadeInHold = 0
    private var hasRendered = false
    // Loudness-matched A/B state (only used when the plan enables it).
    private var matchRmsDry = 0f
    private var matchRmsWet = 0f
    private var matchGainDry = 1f
    private var matchGainWet = 1f
    // Reused scratch for spatial poses (out[0]=azimuth, out[1]=elevation, out[2]=distance).
    private val poseScratch = FloatArray(3)
    private var timeSec = 0f
    private var blockCounter = 0L
    private var avgBlockNanos = 0f
    private var lastSpectTime = -1L

    init {
        masterGainCoeff = DspMath.smoothingCoeff(sampleRate, 30f)
        bypassCoeff = DspMath.smoothingCoeff(sampleRate, 4f)
        val nyq = sampleRate * 0.5f
        val fLo = 30f
        val fHi = min(18000f, nyq * 0.95f)
        for (k in 0 until SPECTRUM_BANDS) {
            val lo = fLo * (fHi / fLo).pow(k.toFloat() / SPECTRUM_BANDS)
            val hi = fLo * (fHi / fLo).pow((k + 1).toFloat() / SPECTRUM_BANDS)
            var bLo = (lo / sampleRate * FFT_SIZE).toInt()
            var bHi = (hi / sampleRate * FFT_SIZE).toInt()
            if (bHi <= bLo) bHi = bLo + 1
            spectBandLo[k] = bLo.coerceIn(1, FFT_SIZE / 2)
            spectBandHi[k] = bHi.coerceIn(1, FFT_SIZE / 2)
        }
    }

    /** Compiles [params] on the calling (control) thread and queues it for the next block. */
    fun setParams(params: EngineParams) {
        pendingPlan = compile(params)
    }

    /**
     * Updates the loudness-normalisation settings (control thread). Picked up at the next block
     * boundary without recompiling the effect plan, so the current playback is never restarted.
     */
    fun setLoudness(settings: LoudnessSettings) {
        normSettings = settings.sanitized()
        normConfigRevision++
    }

    /**
     * Sets the independent software volume. [percent] is 0..150 (100 = unity), [muted] forces
     * silence while keeping the selected percentage. Smoothed over 30 ms; independent from the
     * DSP effects, MIX, SMART and the loudness normaliser.
     */
    fun setVolume(percent: Int, muted: Boolean) {
        val p = percent.coerceIn(0, 150)
        volumeTargetGain = if (muted) 0f else p / 100f
    }

    /**
     * Seeds the normaliser for a new track (control thread): loudness estimate (LUFS) from
     * ReplayGain/R128 tags or a cached measurement, peak (linear) when known, and its origin.
     */
    fun setTrackSeed(lufs: Float = Float.NaN, peakLinear: Float = 0f, source: String = "") {
        normSeedLufs = if (lufs.isFinite() && lufs in -80f..10f) lufs else Float.NaN
        normSeedPeak = if (peakLinear.isFinite() && peakLinear > 0f) peakLinear.coerceAtMost(4f) else 0f
        normSeedLabel = source
        normSeedRevision++
    }

    /** Resets every DSP unit (call when the stream restarts or the device changes). */
    fun reset() {
        Arrays.fill(dryL, 0f); Arrays.fill(dryR, 0f)
        Arrays.fill(workL, 0f); Arrays.fill(workR, 0f)
        eq.reset()
        for (i in 0 until 8) { toneL[i].reset(); toneR[i].reset() }
        bass.reset()
        adaptiveBass.reset()
        for (u in spatialUnits) u.reset()
        immersive.reset(); ambisonics.reset()
        reverb.reset(); haas.reset(); widener.reset(); crossfeed.reset()
        compressor.reset(); nightComp.reset(); loudness.reset(); adaptive.reset(); limiter.reset()
        Arrays.fill(spectRing, 0f)
        spectPos = 0
        Arrays.fill(waveRing, 0f); Arrays.fill(waveA, 0f); Arrays.fill(waveB, 0f)
        wavePos = 0; waveDecim = 0
        bypassBlend = if (plan.bypass) 1f else 0f
        matchRmsDry = 0f; matchRmsWet = 0f; matchGainDry = 1f; matchGainWet = 1f
        telemetry.loudnessMatchGain = 1f
        // Stream restart / seek / track change: restart the loudness measurement from the seed.
        // The normaliser keeps its settings; after a restart the gain ramps from unity toward
        // the target over the configured transition (never a hard jump on the first block).
        loudnessNorm.configure(normSettings)
        loudnessNorm.reset(normSeedLufs, normSeedPeak, normSeedLabel)
        lastNormConfigRevision = normConfigRevision
        lastNormSeedRevision = normSeedRevision
        lastNormMode = normSettings.mode
        lastNormTransitionMs = normSettings.transitionMs
        normGainCoeff = DspMath.smoothingCoeff(sampleRate, normSettings.transitionMs.toFloat())
        smoothNormGain = 1f
        smoothVolumeGain = volumeTargetGain
        telemetry.loudnessGainDb = DspMath.gainToDb(smoothNormGain)
        telemetry.volumeGainDb = DspMath.gainToDb(smoothVolumeGain)
        telemetry.measuredLufs = Float.NaN
        telemetry.measuredPeakDb = -120f
        telemetry.normalizationSource = loudnessNorm.sourceLabel
        telemetry.bypassThroughLimiter = false
        visCount = 0
        bypassOutputLatched = false
        queuedPlan = null
        fadeOutActive = false
        swapFade = 1f
        fadeInHold = 0
        hasRendered = false
        timeSec = 0f
    }

    /** True when moving from [old] to [new] changes which effects produce the output. */
    private fun needsSwapFade(old: CompiledPlan, new: CompiledPlan): Boolean =
        old.bypass != new.bypass || old.loudnessMatch != new.loudnessMatch ||
            old.activeTypes != new.activeTypes || old.spatial.size != new.spatial.size

    /** Applies the 4 ms swap fade to one block and swaps the queued plan once fully faded out. */
    private fun applySwapFade(n: Int, outL: FloatArray, outR: FloatArray) {
        if (!fadeOutActive && swapFade >= 1f && fadeInHold == 0) return
        var reachedZero = false
        for (i in 0 until n) {
            if (fadeOutActive) {
                swapFade -= swapFadeStep
                if (swapFade <= 0f) { swapFade = 0f; reachedZero = true }
                if (swapFade < 1f) { outL[i] *= swapFade; outR[i] *= swapFade }
            } else if (fadeInHold > 0) {
                // Let the cleared limiter look-ahead fill with the new plan before fading in.
                fadeInHold--
                outL[i] = 0f; outR[i] = 0f
            } else {
                swapFade += swapFadeStep
                if (swapFade > 1f) swapFade = 1f
                if (swapFade < 1f) { outL[i] *= swapFade; outR[i] *= swapFade }
            }
        }
        if (reachedZero) {
            fadeOutActive = false
            val next = queuedPlan
            if (next != null) {
                queuedPlan = null
                plan = next
                applyPlan(next)
                // Drop the old plan's look-ahead tail so it cannot interleave with the new plan.
                limiter.reset()
                fadeInHold = limiter.lookahead
            }
        }
    }


    /**
     * Applies an orientation offset from head tracking. [yawDeg] and [pitchDeg]
     * are smoothed upstream; values are clamped so the scene can never flip.
     * Safe to call from any thread: only volatile floats are written.
     */
    fun setHeadPose(yawDeg: Float, pitchDeg: Float) {
        headYawRad = (DspMath.clamp(yawDeg, -90f, 90f) * (PI.toFloat() / 180f))
        headPitchShift = -DspMath.clamp(pitchDeg, -45f, 45f) * (PI.toFloat() / 180f) * 0.65f
    }

    /** Copies the latest normalized spectrum (0..1 per band). */
    fun copySpectrum(dest: FloatArray) {
        val src = if (spectrumPublished == 0) spectrumA else spectrumB
        val n = min(dest.size, SPECTRUM_BANDS)
        System.arraycopy(src, 0, dest, 0, n)
    }

    /** Copies the latest decimated output waveform (real samples, ~800 Hz, -1..1). */
    fun copyWaveform(dest: FloatArray) {
        val src = if (wavePublished == 0) waveA else waveB
        val n = min(dest.size, WAVE_POINTS)
        System.arraycopy(src, 0, dest, 0, n)
    }

    /** Copies the current spatial sources into [dest]. Returns the number of valid entries. */
    fun copySources(dest: Array<LayerVis>): Int {
        val count = visCount
        val n = min(min(count, dest.size), MAX_VIS)
        for (i in 0 until n) {
            val s = vis[i]; val d = dest[i]
            d.type = s.type; d.mix = s.mix; d.azimuthRad = s.azimuthRad; d.elevation = s.elevation; d.distance = s.distance
        }
        return n
    }

    // -----------------------------------------------------------------------
    // Plan compilation (control thread)
    // -----------------------------------------------------------------------

    private fun compile(p: EngineParams): CompiledPlan {
        val masterIntensity = DspMath.clamp(p.masterIntensity, 0f, 1.5f)
        val active = ArrayList<LayerConfig>(p.layers.size)
        for (layer in p.layers) {
            if (!layer.enabled) continue
            val m = DspMath.clamp(layer.mix * masterIntensity, 0f, 1f)
            if (m <= 0.001f) continue
            val sanitized = EffectSpecs.sanitize(layer.type, layer.params)
            active += layer.copy(mix = m, params = sanitized)
        }
        var gainSum = p.masterGainDb
        for (l in active) gainSum += l.gainDb
        val masterGain = DspMath.dbToGain(DspMath.clamp(gainSum, -24f, 12f))

        val eqGains = FloatArray(10)
        val eqOn = BooleanArray(10)
        val toneGains = FloatArray(8)
        var bassOn = false; var bassMix = 0f; var bassBoost = 0f; var bassHarm = 0f

        val spatial = ArrayList<SpatialPlan>(MAX_SPATIAL)
        var immersivePlan: ImmersivePlan? = null
        var ambisonicsPlan: AmbisonicsPlan? = null
        var reverbPlan: ReverbPlan? = null
        var haasPlan: HaasPlan? = null
        var widenerPlan: WidenerPlan? = null
        var crossfeedPlan: CrossfeedPlan? = null
        var compPlan: CompPlan? = null
        var nightPlan: NightPlan? = null
        var loudPlan: LoudPlan? = null
        var adaptPlan: AdaptPlan? = null
        var adaptBassPlan: AdaptBassPlan? = null
        var limiterCeiling = DspMath.clamp(p.limiterCeiling, 0.5f, 0.98f)
        var limiterRelease = DspMath.clamp(p.limiterReleaseMs, 30f, 400f)
        val types = LinkedHashSet<EffectType>()

        for (l in active) {
            val m = l.mix
            val g = DspMath.dbToGain(DspMath.clamp(l.gainDb, -24f, 12f))
            val pr = l.params
            types += l.type
            when (l.type) {
                EffectType.SPATIAL_3D -> if (spatial.size < MAX_SPATIAL) {
                    // v0.7.4: static placement (no motion at all). A fixed, gentle lateral offset of
                    // the image (≈ 0.16 pan, ~2 dB inter-ear level difference) gives 3D a real static
                    // identity distinct from bypass without any orbiting; the original side signal
                    // is kept at stereoKeep so the stereo image is not narrowed.
                    spatial += SpatialPlan(
                        slot = spatial.size, type = l.type, mix = m, gain = g, moving = false,
                        speedHz = 0f, radius = l.param("width", 0.6f) * 0.55f, depth = 0f, elevationAmount = l.param("elevation", 0f),
                        baseDistance = l.param("depth", 0.25f), focus = l.param("focus", 0f),
                        stereoKeep = l.param("stereoKeep", l.param("width", 0.6f)), hrtf = l.param("hrtf", 0.45f),
                        phaseRad = 0.5f, wobble = 0f, rhythm = 0f,
                    )
                }
                EffectType.BINAURAL -> if (spatial.size < MAX_SPATIAL) {
                    spatial += SpatialPlan(
                        slot = spatial.size, type = l.type, mix = m, gain = g, moving = false,
                        speedHz = 0f, radius = 0f, depth = 0f, elevationAmount = l.param("elevation", 0f),
                        baseDistance = l.param("distance", 0.3f), focus = l.param("focus", 0f),
                        stereoKeep = l.param("stereoKeep", l.param("width", 0.7f)), hrtf = l.param("hrtf", 1f),
                        phaseRad = 0f, wobble = 0f, rhythm = 0f,
                    )
                }
                EffectType.ORBIT_4D, EffectType.ORBIT_8D, EffectType.LAYER_16D -> if (spatial.size < MAX_SPATIAL) {
                    spatial += SpatialPlan(
                        slot = spatial.size, type = l.type, mix = m, gain = g, moving = true,
                        speedHz = l.param("speed", 0.15f), radius = l.param("radius", 0.8f),
                        depth = l.param("depth", 0.35f), elevationAmount = l.param("elevation", 0.25f),
                        baseDistance = l.param("distance", 0.35f), focus = 0f,
                        stereoKeep = l.param("stereoKeep", 0.7f), hrtf = l.param("hrtf", 0.65f),
                        phaseRad = l.param("phase", 0f) * DspMath.TWO_PI, wobble = l.param("wobble", 0.15f),
                        rhythm = l.param("rhythm", 0f),
                    )
                }
                EffectType.IMMERSIVE -> {
                    val cand = ImmersivePlan(m, g, l.param("width", 0.75f), l.param("air", 0.6f), l.param("reflections", 0.6f))
                    if (immersivePlan == null || m > immersivePlan.mix) immersivePlan = cand
                }
                EffectType.AMBISONICS -> {
                    val cand = AmbisonicsPlan(
                        m, g, l.param("rotationSpeed", 0.05f), l.param("speakerAngle", 1.1f), l.param("binaural", 1f) >= 0.5f,
                    )
                    if (ambisonicsPlan == null || m > ambisonicsPlan.mix) ambisonicsPlan = cand
                }
                EffectType.CUSTOM_EQ -> for (i in 0 until 10) {
                    val band = l.param("band$i", 0f) * m
                    if (abs(band) > 0.01f) { eqGains[i] += band; eqOn[i] = true }
                }
                EffectType.BASS_ENHANCE -> if (!bassOn || m > bassMix) {
                    bassOn = true; bassMix = m; bassBoost = l.param("boost", 5f) * m; bassHarm = l.param("harmonics", 0.35f)
                }
                EffectType.TREBLE_DETAIL -> {
                    toneGains[4] += l.param("presence", 2f) * m
                    toneGains[7] += l.param("air", 3.5f) * m
                }
                EffectType.VOCAL_CLARITY -> {
                    toneGains[3] += l.param("presence", 3.5f) * m
                    toneGains[1] += l.param("warmth", 1f) * 0.8f * m
                    toneGains[6] += -4.5f * l.param("deharsh", 0.6f) * m
                }
                EffectType.DIALOGUE -> {
                    val intel = l.param("intelligibility", 0.7f)
                    val warmth = l.param("warmth", 0.3f)
                    toneGains[2] += 4f * intel * m
                    toneGains[5] += 3f * intel * m
                    toneGains[0] += -3f * intel * m
                    toneGains[7] += 2f * intel * m
                    toneGains[1] += 3f * warmth * m
                    toneGains[6] += -0.5f * intel * m
                }
                EffectType.REVERB -> {
                    val cand = ReverbPlan(
                        m, g, l.param("room", 0.72f), l.param("damping", 0.35f),
                        l.param("width", 1f), l.param("preDelay", 18f),
                    )
                    if (reverbPlan == null || m > reverbPlan.mix) reverbPlan = cand
                }
                EffectType.HAAS_SPACE -> {
                    val send = m * l.param("mix", 0.25f)
                    if (haasPlan == null || send > haasPlan.send) haasPlan = HaasPlan(send, l.param("delay", 14f))
                }
                EffectType.STEREO_WIDENING -> {
                    val cand = WidenerPlan(
                        m, g, l.param("width", 1.5f), l.param("bassMono", 140f), l.param("protectMono", 1f) >= 0.5f,
                    )
                    if (widenerPlan == null || m > widenerPlan.mix) widenerPlan = cand
                }
                EffectType.CROSSFEED -> {
                    val cand = CrossfeedPlan(m, g, l.param("level", 0.45f))
                    if (crossfeedPlan == null || m > crossfeedPlan.mix) crossfeedPlan = cand
                }
                EffectType.COMPRESSOR -> {
                    val cand = CompPlan(
                        m, g, l.param("threshold", -20f), l.param("ratio", 4f), l.param("attack", 12f),
                        l.param("release", 180f), l.param("knee", 6f), l.param("makeup", 3f),
                    )
                    if (compPlan == null || m > compPlan.mix) compPlan = cand
                }
                EffectType.NIGHT_MODE -> {
                    val cand = NightPlan(m, g, l.param("amount", 0.7f))
                    if (nightPlan == null || m > nightPlan.mix) nightPlan = cand
                }
                EffectType.LOUDNESS_BALANCE -> {
                    val cand = LoudPlan(m, g, l.param("target", -19f), l.param("maxBoost", 6f))
                    if (loudPlan == null || m > loudPlan.mix) loudPlan = cand
                }
                EffectType.ADAPTIVE -> {
                    val cand = AdaptPlan(m * l.param("amount", 0.6f), l.param("maxBoost", 5f))
                    if (adaptPlan == null || cand.amount > adaptPlan.amount) adaptPlan = cand
                }
                EffectType.ADAPTIVE_BASS -> {
                    val cand = AdaptBassPlan(m, l.param("maxBoost", 6f), l.param("target", 0.35f))
                    if (adaptBassPlan == null || cand.mix > adaptBassPlan.mix) adaptBassPlan = cand
                }
                EffectType.LIMITER -> {
                    val ceil = DspMath.lerp(0.97f, l.param("ceiling", 0.89f), m)
                    if (ceil < limiterCeiling) limiterCeiling = ceil
                    limiterRelease = l.param("release", limiterRelease)
                }
            }
        }
        var eqActive = false
        for (i in 0 until 10) if (eqOn[i]) eqActive = true
        var toneActive = false
        for (i in 0 until 8) {
            toneGains[i] = DspMath.clamp(toneGains[i], -12f, 12f)
            if (abs(toneGains[i]) >= 0.05f) toneActive = true
        }
        return CompiledPlan(
            bypass = p.bypass,
            masterGain = masterGain,
            limiterCeiling = limiterCeiling.coerceIn(0.5f, 0.98f),
            limiterReleaseMs = limiterRelease.coerceIn(30f, 400f),
            eqActive = eqActive, eqGains = eqGains,
            bassActive = bassOn, bassBoostDb = DspMath.clamp(bassBoost, 0f, 9f), bassHarmonics = bassHarm,
            toneActive = toneActive, toneGains = toneGains,
            spatial = spatial, immersive = immersivePlan, ambisonics = ambisonicsPlan,
            reverb = reverbPlan, haas = haasPlan, widener = widenerPlan, crossfeed = crossfeedPlan,
            compressor = compPlan, night = nightPlan, loudness = loudPlan, adaptive = adaptPlan,
            adaptiveBass = adaptBassPlan,
            activeTypes = types.toList(),
            loudnessMatch = p.abLoudnessMatch,
        )
    }

    private val zeroEq = FloatArray(10)

    /** Applies a compiled plan to the processing units (audio thread, block boundary). */
    private fun applyPlan(pl: CompiledPlan) {
        if (pl.eqActive) eq.setBands(pl.eqGains) else eq.setBands(zeroEq)
        // Reverb / haas / widener / crossfeed parameters are pushed right before use.
        limiter.ceiling = pl.limiterCeiling
        limiter.releaseMs = pl.limiterReleaseMs
        // Tone stack
        toneAny = pl.toneActive
        for (i in 0 until 8) {
            val g = pl.toneGains[i]
            if (abs(g) < 0.05f) {
                if (toneOn[i]) {
                    toneOn[i] = false
                    toneL[i].setIdentity(); toneR[i].setIdentity()
                }
            } else {
                val f = min(toneFreqs[i], sampleRate * 0.45f)
                toneL[i].set(toneTypes[i], sampleRate, f, toneQ[i], g)
                toneR[i].set(toneTypes[i], sampleRate, f, toneQ[i], g)
                toneOn[i] = true
            }
        }
    }

    // -----------------------------------------------------------------------
    // Rendering (audio thread)
    // -----------------------------------------------------------------------

    /**
     * Renders [frames] samples. Input buffers are read, output buffers are
     * written; they may be the same arrays. [frames] must be <= [maxFrames].
     */
    fun render(inL: FloatArray, inR: FloatArray, outL: FloatArray, outR: FloatArray, frames: Int) {
        val n = min(frames, maxFrames)
        val t0 = System.nanoTime()

        val pending = pendingPlan
        if (pending != null) {
            pendingPlan = null
            if (fadeOutActive) {
                // Another request arrived during the fade-out: the latest plan wins.
                queuedPlan = pending
            } else if (hasRendered && needsSwapFade(plan, pending)) {
                // Fade the current output out first; the new plan is applied and faded in at zero.
                queuedPlan = pending
                fadeOutActive = true
            } else {
                plan = pending
                applyPlan(pending)
                queuedPlan = null
            }
        }
        val pl = plan

        if (masterGainCoeff <= 0f) { masterGainCoeff = 0.002f; bypassCoeff = 0.02f }

        // Loudness settings / track seeds arrive from the control thread as volatile hand-offs.
        val ns = normSettings
        if (normConfigRevision != lastNormConfigRevision) {
            lastNormConfigRevision = normConfigRevision
            // Any mode change (including OFF -> TRACK or TRACK -> OFF) is applied through the
            // sample-by-sample smoothing below, never by a hard jump of smoothNormGain.
            lastNormMode = ns.mode
            loudnessNorm.configure(ns)
        }
        if (normSeedRevision != lastNormSeedRevision) {
            lastNormSeedRevision = normSeedRevision
            loudnessNorm.reset(normSeedLufs, normSeedPeak, normSeedLabel)
        }
        if (ns.transitionMs != lastNormTransitionMs) {
            lastNormTransitionMs = ns.transitionMs
            normGainCoeff = DspMath.smoothingCoeff(sampleRate, ns.transitionMs.toFloat())
        }

        // Sanitize input (NaN / Inf never reach the graph).
        for (i in 0 until n) {
            var l = inL[i]; var r = inR[i]
            if (!DspMath.isFinite(l)) l = 0f
            if (!DspMath.isFinite(r)) r = 0f
            dryL[i] = l; dryR[i] = r
        }

        // Loudness analysis always runs on the pre-DSP PCM, before the effects and the gain.
        val normActive = ns.mode != LoudnessMode.OFF
        if (normActive) loudnessNorm.process(dryL, dryR, n)
        val volumeNeutral = volumeTargetGain == 1f && smoothVolumeGain == 1f
        // Keep the output stage (and its smoothing) active while a normalisation gain is still
        // ramping back to unity after a mode/seed change, so bypass cannot jump abruptly.
        val gainSettling = smoothNormGain != 1f
        val outputStageActive = normActive || !volumeNeutral || pl.loudnessMatch || gainSettling
        if (!pl.bypass) bypassOutputLatched = false else if (outputStageActive) bypassOutputLatched = true

        // True bypass: once the crossfade is complete AND no output-stage gain is active, the
        // original signal is copied bit-exactly (limiter included, latency handled upstream).
        // With normalisation or a non-unity software volume, the output stage below still applies
        // so these two controls stay independent from the effects and from bypass.
        if (pl.bypass && bypassBlend > 0.995f && !pl.loudnessMatch && !normActive && volumeNeutral && !gainSettling && !bypassOutputLatched) {
            telemetry.loudnessMatchGain = 1f
            telemetry.loudnessGainDb = 0f
            telemetry.volumeGainDb = 0f
            telemetry.measuredLufs = loudnessNorm.integratedLufs
            telemetry.measuredPeakDb = DspMath.gainToDb(if (loudnessNorm.truePeakLinear > 0f) loudnessNorm.truePeakLinear else loudnessNorm.samplePeakLinear)
            telemetry.normalizationSource = loudnessNorm.sourceLabel
            telemetry.bypassThroughLimiter = false
            telemetry.loudnessBlocks = loudnessNorm.measuredBlocks
            for (i in 0 until n) { outL[i] = dryL[i]; outR[i] = dryR[i] }
            applySwapFade(n, outL, outR)
            publishMetersAndSpectrum(n, outL, outR, 0f, 0f, dryBypass = true)
            finishBlock(n, t0)
            return
        }

        // 1. Tonal stage ------------------------------------------------------
        System.arraycopy(dryL, 0, workL, 0, n)
        System.arraycopy(dryR, 0, workR, 0, n)
        if (pl.adaptiveBass != null) {
            val ab = pl.adaptiveBass
            adaptiveBass.maxBoostDb = ab.maxBoost * ab.mix
            adaptiveBass.targetShare = ab.targetShare
            adaptiveBass.process(workL, workR, n, sampleRate)
        }
        if (pl.bassActive) {
            bass.boostDb = pl.bassBoostDb
            bass.harmonics = pl.bassHarmonics
            bass.process(workL, workR, n)
        }
        if (pl.eqActive) eq.process(workL, workR, n)
        if (toneAny) {
            for (i in 0 until 8) {
                if (!toneOn[i]) continue
                val bl = toneL[i]; val br = toneR[i]
                for (k in 0 until n) {
                    workL[k] = bl.process(workL[k])
                    workR[k] = br.process(workR[k])
                }
            }
        }

        // 2. Spatial stage (parallel blend) -----------------------------------
        val hasImmersive = pl.immersive != null
        val hasAmbisonics = pl.ambisonics != null
        if (pl.spatial.isNotEmpty() || hasImmersive || hasAmbisonics) {
            System.arraycopy(workL, 0, spInL, 0, n)
            System.arraycopy(workR, 0, spInR, 0, n)
            Arrays.fill(accL, 0, n, 0f)
            Arrays.fill(accR, 0, n, 0f)
            var sumMix = 0f
            var visIdx = 0

            for (sp in pl.spatial) {
                sumMix += sp.mix
                val unit = spatialUnits[sp.slot]
                var off = 0
                while (off < n) {
                    val bn = min(SUB_BLOCK, n - off)
                    computePose(sp, timeSec + off.toFloat() / sampleRate, poseScratch)
                    unit.process(spInL, spInR, unitL, unitR, off, bn, poseScratch[0], poseScratch[1], poseScratch[2], sp.stereoKeep, sp.hrtf)
                    off += bn
                }
                val g = sp.mix * sp.gain
                for (i in 0 until n) {
                    accL[i] += unitL[i] * g
                    accR[i] += unitR[i] * g
                }
                if (visIdx < MAX_VIS) {
                    val v = vis[visIdx++]
                    computePose(sp, timeSec + n.toFloat() / sampleRate, poseScratch)
                    v.type = sp.type; v.mix = sp.mix; v.azimuthRad = poseScratch[0]; v.elevation = poseScratch[1]; v.distance = poseScratch[2]
                }
            }

            pl.immersive?.let { im ->
                sumMix += im.mix
                System.arraycopy(spInL, 0, unitL, 0, n)
                System.arraycopy(spInR, 0, unitR, 0, n)
                immersive.width = im.width
                immersive.air = im.air
                immersive.reflections = im.reflections
                immersive.process(unitL, unitR, n)
                val g = im.mix * im.gain
                for (i in 0 until n) {
                    accL[i] += unitL[i] * g
                    accR[i] += unitR[i] * g
                }
                if (visIdx < MAX_VIS) {
                    val v = vis[visIdx++]
                    v.type = EffectType.IMMERSIVE; v.mix = im.mix; v.azimuthRad = 0f; v.elevation = 0.2f; v.distance = 0.15f
                }
            }

            pl.ambisonics?.let { am ->
                sumMix += am.mix
                var off = 0
                while (off < n) {
                    val bn = min(SUB_BLOCK, n - off)
                    val rot = DspMath.TWO_PI * am.rotationSpeed * (timeSec + off.toFloat() / sampleRate) + headYawRad
                    ambisonics.process(spInL, spInR, unitL, unitR, off, bn, rot, am.speakerAngle, am.binaural)
                    off += bn
                }
                val g = am.mix * am.gain
                for (i in 0 until n) {
                    accL[i] += unitL[i] * g
                    accR[i] += unitR[i] * g
                }
                if (visIdx < MAX_VIS) {
                    val v = vis[visIdx++]
                    v.type = EffectType.AMBISONICS; v.mix = am.mix
                    v.azimuthRad = DspMath.TWO_PI * am.rotationSpeed * (timeSec + n.toFloat() / sampleRate) + headYawRad
                    v.elevation = 0f; v.distance = 0.25f
                }
            }
            visCount = visIdx

            val dryRemain = max(0f, 1f - sumMix)
            for (i in 0 until n) {
                var l = spInL[i] * dryRemain + accL[i]
                var r = spInR[i] * dryRemain + accR[i]
                if (!DspMath.isFinite(l)) l = 0f
                if (!DspMath.isFinite(r)) r = 0f
                workL[i] = l; workR[i] = r
            }
        } else if (visCount != 0) {
            visCount = 0
        }

        // 3. Space stage ------------------------------------------------------
        pl.reverb?.let { rv ->
            reverb.roomSize = rv.room
            reverb.damping = rv.damping
            reverb.width = rv.width
            reverb.preDelayMs = rv.preDelayMs
            reverb.processWet(workL, workR, wetL, wetR, n)
            val g = rv.mix * rv.gain
            for (i in 0 until n) {
                workL[i] += wetL[i] * g
                workR[i] += wetR[i] * g
            }
        }
        pl.haas?.let { h ->
            haas.delayMs = h.delayMs
            haas.mix = h.send
            haas.process(workL, workR, n)
        }

        // 4. Stereo stage -----------------------------------------------------
        pl.widener?.let { w ->
            System.arraycopy(workL, 0, tmpL, 0, n)
            System.arraycopy(workR, 0, tmpR, 0, n)
            widener.width = w.width
            widener.bassMonoHz = w.bassMonoHz
            widener.protectMono = w.protectMono
            widener.process(workL, workR, n, sampleRate)
            blendWet(workL, workR, tmpL, tmpR, n, w.mix, w.gain)
        }
        pl.crossfeed?.let { c ->
            System.arraycopy(workL, 0, tmpL, 0, n)
            System.arraycopy(workR, 0, tmpR, 0, n)
            crossfeed.level = c.level
            crossfeed.process(workL, workR, n)
            blendWet(workL, workR, tmpL, tmpR, n, c.mix, c.gain)
        }

        // 5. Dynamics stage ---------------------------------------------------
        var compGr = 0f
        pl.adaptive?.let { a ->
            adaptive.amount = a.amount
            adaptive.maxBoostDb = a.maxBoost
            adaptive.process(workL, workR, n, sampleRate)
        }
        pl.night?.let { nt ->
            System.arraycopy(workL, 0, tmpL, 0, n)
            System.arraycopy(workR, 0, tmpR, 0, n)
            nightComp.thresholdDb = -18f - 16f * nt.amount
            nightComp.ratio = 1.5f + 3.5f * nt.amount
            nightComp.attackMs = 25f
            nightComp.releaseMs = 250f
            nightComp.kneeDb = 8f
            nightComp.makeupDb = 2.5f * nt.amount
            nightComp.process(workL, workR, n, sampleRate)
            compGr = max(compGr, nightComp.meterMaxGrDb)
            nightComp.resetMeter()
            blendWet(workL, workR, tmpL, tmpR, n, nt.mix, nt.gain)
        }
        pl.compressor?.let { c ->
            System.arraycopy(workL, 0, tmpL, 0, n)
            System.arraycopy(workR, 0, tmpR, 0, n)
            compressor.thresholdDb = c.threshold
            compressor.ratio = c.ratio
            compressor.attackMs = c.attack
            compressor.releaseMs = c.release
            compressor.kneeDb = c.knee
            compressor.makeupDb = c.makeup
            compressor.process(workL, workR, n, sampleRate)
            compGr = max(compGr, compressor.meterMaxGrDb)
            compressor.resetMeter()
            blendWet(workL, workR, tmpL, tmpR, n, c.mix, c.gain)
        }
        pl.loudness?.let { l ->
            System.arraycopy(workL, 0, tmpL, 0, n)
            System.arraycopy(workR, 0, tmpR, 0, n)
            loudness.targetRmsDb = l.target
            loudness.maxBoostDb = l.maxBoost
            loudness.process(workL, workR, n, sampleRate)
            blendWet(workL, workR, tmpL, tmpR, n, l.mix, l.gain)
        }

        // 6. Master gain (smoothed) -------------------------------------------
        val targetGain = if (pl.bypass) 1f else pl.masterGain
        if (smoothMasterGain != targetGain) {
            for (i in 0 until n) {
                smoothMasterGain += (targetGain - smoothMasterGain) * masterGainCoeff
                workL[i] *= smoothMasterGain
                workR[i] *= smoothMasterGain
            }
            if (abs(targetGain - smoothMasterGain) < 1e-4f) smoothMasterGain = targetGain
        } else if (smoothMasterGain != 1f) {
            val g = smoothMasterGain
            for (i in 0 until n) { workL[i] *= g; workR[i] *= g }
        }

        val bypassTarget = if (pl.bypass) 1f else 0f
        // The output stage (loudness normalisation / software volume) stays active in bypass;
        // only the neutral case (OFF + 100 % + no A/B loudness match) keeps the historical
        // fast path and the original wet-limiter-only structure, so bit-exact bypass is preserved.
        var limGr: Float
        if (!outputStageActive) {
            // Historical path: effects -> master gain -> limiter -> bypass crossfade.
            limiter.process(workL, workR, n, sampleRate)
            limGr = limiter.meterMaxGrDb
            limiter.resetMeter()
            if (bypassBlend != bypassTarget) {
                for (i in 0 until n) {
                    bypassBlend += (bypassTarget - bypassBlend) * bypassCoeff
                    val b = DspMath.clamp(bypassBlend, 0f, 1f)
                    var l = workL[i] * (1f - b) + dryL[i] * b
                    var r = workR[i] * (1f - b) + dryR[i] * b
                    if (!DspMath.isFinite(l)) l = 0f
                    if (!DspMath.isFinite(r)) r = 0f
                    outL[i] = DspMath.clamp(l, -1.5f, 1.5f)
                    outR[i] = DspMath.clamp(r, -1.5f, 1.5f)
                }
                if (abs(bypassTarget - bypassBlend) < 1e-4f) bypassBlend = bypassTarget
            } else {
                val b = DspMath.clamp(bypassBlend, 0f, 1f)
                if (b >= 1f) {
                    for (i in 0 until n) { outL[i] = dryL[i]; outR[i] = dryR[i] }
                } else {
                    for (i in 0 until n) {
                        outL[i] = workL[i]; outR[i] = workR[i]
                    }
                }
            }
            applySwapFade(n, outL, outR)
            telemetry.loudnessMatchGain = 1f
            telemetry.loudnessGainDb = 0f
            telemetry.volumeGainDb = 0f
            telemetry.bypassThroughLimiter = false
        } else {
            // 7. Optional loudness-matched A/B (dry and wet brought to the same RMS).
            var dryGain = 1f
            var wetGain = 1f
            if (pl.loudnessMatch) {
                var dryPow = 0.0
                var wetPow = 0.0
                for (i in 0 until n) {
                    val dl = dryL[i]; val dr = dryR[i]
                    val wl = workL[i]; val wr = workR[i]
                    dryPow += dl * dl + dr * dr
                    wetPow += wl * wl + wr * wr
                }
                val pd = (dryPow / (2.0 * n)).toFloat()
                val pw = (wetPow / (2.0 * n)).toFloat()
                val kRms = 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.4f))
                val kGain = 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.08f))
                matchRmsDry += (pd - matchRmsDry) * kRms
                matchRmsWet += (pw - matchRmsWet) * kRms
                val target = min(matchRmsDry, matchRmsWet)
                val gd = if (matchRmsDry > 1e-9f) sqrt(target / matchRmsDry) else 1f
                val gw = if (matchRmsWet > 1e-9f) sqrt(target / matchRmsWet) else 1f
                matchGainDry += (gd.coerceIn(0.25f, 1f) - matchGainDry) * kGain
                matchGainWet += (gw.coerceIn(0.25f, 1f) - matchGainWet) * kGain
                dryGain = matchGainDry
                wetGain = matchGainWet
            } else if (matchGainDry != 1f || matchGainWet != 1f) {
                matchGainDry = 1f; matchGainWet = 1f; matchRmsDry = 0f; matchRmsWet = 0f
            }

            // 8. Output gain stage + bypass crossfade:
            // effects -> master gain -> loudness normalisation -> software volume -> blend ->
            // mandatory limiter. Normalisation and volume apply to both wet and bypassed signals.
            val targetNorm = if (normActive) loudnessNorm.gainLinear else 1f
            val targetVol = volumeTargetGain
            if (bypassBlend != bypassTarget) {
                for (i in 0 until n) {
                    if (smoothNormGain != targetNorm) {
                        smoothNormGain += (targetNorm - smoothNormGain) * normGainCoeff
                        if (abs(targetNorm - smoothNormGain) < 1e-4f) smoothNormGain = targetNorm
                    }
                    if (smoothVolumeGain != targetVol) {
                        smoothVolumeGain += (targetVol - smoothVolumeGain) * volumeGainCoeff
                        if (abs(targetVol - smoothVolumeGain) < 1e-4f) smoothVolumeGain = targetVol
                    }
                    bypassBlend += (bypassTarget - bypassBlend) * bypassCoeff
                    val b = DspMath.clamp(bypassBlend, 0f, 1f)
                    val g = smoothNormGain * smoothVolumeGain
                    var l = (workL[i] * (1f - b) * wetGain + dryL[i] * b * dryGain) * g
                    var r = (workR[i] * (1f - b) * wetGain + dryR[i] * b * dryGain) * g
                    if (!DspMath.isFinite(l)) l = 0f
                    if (!DspMath.isFinite(r)) r = 0f
                    outL[i] = l; outR[i] = r
                }
                if (abs(bypassTarget - bypassBlend) < 1e-4f) bypassBlend = bypassTarget
            } else {
                val b = DspMath.clamp(bypassBlend, 0f, 1f)
                val wetMix = (1f - b) * wetGain
                val dryMix = b * dryGain
                if (smoothNormGain != targetNorm || smoothVolumeGain != targetVol) {
                    for (i in 0 until n) {
                        if (smoothNormGain != targetNorm) {
                            smoothNormGain += (targetNorm - smoothNormGain) * normGainCoeff
                            if (abs(targetNorm - smoothNormGain) < 1e-4f) smoothNormGain = targetNorm
                        }
                        if (smoothVolumeGain != targetVol) {
                            smoothVolumeGain += (targetVol - smoothVolumeGain) * volumeGainCoeff
                            if (abs(targetVol - smoothVolumeGain) < 1e-4f) smoothVolumeGain = targetVol
                        }
                        val g = smoothNormGain * smoothVolumeGain
                        var l = (workL[i] * wetMix + dryL[i] * dryMix) * g
                        var r = (workR[i] * wetMix + dryR[i] * dryMix) * g
                        if (!DspMath.isFinite(l)) l = 0f
                        if (!DspMath.isFinite(r)) r = 0f
                        outL[i] = l; outR[i] = r
                    }
                } else {
                    val g = smoothNormGain * smoothVolumeGain
                    for (i in 0 until n) {
                        var l = (workL[i] * wetMix + dryL[i] * dryMix) * g
                        var r = (workR[i] * wetMix + dryR[i] * dryMix) * g
                        if (!DspMath.isFinite(l)) l = 0f
                        if (!DspMath.isFinite(r)) r = 0f
                        outL[i] = l; outR[i] = r
                    }
                }
            }
            // 9. Mandatory safety limiter on the final signal (normalisation + volume included).
            limiter.process(outL, outR, n, sampleRate)
            limGr = limiter.meterMaxGrDb
            limiter.resetMeter()
            applySwapFade(n, outL, outR)
            telemetry.loudnessMatchGain = if (pl.loudnessMatch) (if (pl.bypass) dryGain else wetGain) else 1f
            telemetry.loudnessGainDb = if (smoothNormGain > 1e-6f) DspMath.gainToDb(smoothNormGain) else -120f
            telemetry.volumeGainDb = if (smoothVolumeGain > 1e-6f) DspMath.gainToDb(smoothVolumeGain) else -120f
            telemetry.bypassThroughLimiter = bypassTarget >= 0.995f
        }
        telemetry.measuredLufs = loudnessNorm.integratedLufs
        telemetry.measuredPeakDb = DspMath.gainToDb(max(loudnessNorm.truePeakLinear, if (loudnessNorm.samplePeakLinear > 0f) loudnessNorm.samplePeakLinear else 0f))
        telemetry.normalizationSource = loudnessNorm.sourceLabel
        telemetry.loudnessBlocks = loudnessNorm.measuredBlocks

        publishMetersAndSpectrum(n, outL, outR, limGr, compGr, dryBypass = false)
        finishBlock(n, t0)
    }

    private fun blendWet(workL: FloatArray, workR: FloatArray, dryL: FloatArray, dryR: FloatArray, n: Int, mix: Float, gain: Float) {
        val dryGain = 1f - mix
        if (mix >= 0.999f && gain == 1f) return
        for (i in 0 until n) {
            workL[i] = (dryL[i] * dryGain + workL[i] * mix) * gain
            workR[i] = (dryR[i] * dryGain + workR[i] * mix) * gain
        }
    }

    /** Allocation-free pose computation for the audio thread. Writes az/elev/dist into out[0..2]. */
    private fun computePose(sp: SpatialPlan, time: Float, out: FloatArray) {
        if (sp.moving) {
            val pulse = DspMath.clamp(beatPulse, 0f, 1f)
            val speed = sp.speedHz * (1f + sp.rhythm * 0.7f * pulse)
            OrbitTrajectory.poseInto(time, speed, sp.radius, sp.depth, sp.elevationAmount, sp.phaseRad, sp.wobble, sp.baseDistance, out)
        } else {
            out[0] = sp.focus * (PI.toFloat() / 2f); out[1] = sp.elevationAmount; out[2] = sp.baseDistance
        }
        // Head tracking rotates the whole scene: the panner azimuth is limited to the sides
        // (the HRTF-lite model has no front/back discrimination) and elevation cues shift with pitch.
        val yaw = headYawRad
        if (yaw != 0f) out[0] = (out[0] + yaw).coerceIn(-1.5533f, 1.5533f)
        if (headPitchShift != 0f) out[1] = (out[1] + headPitchShift).coerceIn(-1f, 1f)
    }

    private fun publishMetersAndSpectrum(n: Int, outL: FloatArray, outR: FloatArray, limGr: Float, compGr: Float, dryBypass: Boolean) {
        val t = telemetry
        var inPeak = 0f; var outPeak = 0f
        var lSum = 0.0; var rSum = 0.0; var lrSum = 0.0
        var clipCount = 0
        for (i in 0 until n) {
            val il = dryL[i]; val ir = dryR[i]
            val aIn = max(abs(il), abs(ir))
            if (aIn > inPeak) inPeak = aIn
            if (aIn >= 0.985f) clipCount++
            val yoL = outL[i]; val yoR = outR[i]
            val aOut = max(abs(yoL), abs(yoR))
            if (aOut > outPeak) outPeak = aOut
            lSum += yoL.toDouble() * yoL
            rSum += yoR.toDouble() * yoR
            lrSum += yoL.toDouble() * yoR
        }
        val rms = sqrt(((lSum + rSum) / (2.0 * max(1, n))).toFloat())
        t.inPeak = inPeak
        t.outPeak = outPeak
        t.outRms = rms
        t.limiterGrDb = limGr
        t.compressorGrDb = compGr
        t.correlation = when {
            lSum <= 1e-9 && rSum <= 1e-9 -> 1f // total silence: neutral value
            lSum <= 1e-9 || rSum <= 1e-9 -> 0f // only one channel carries signal: no inter-channel correlation
            else -> (lrSum / sqrt(lSum * rSum)).toFloat().coerceIn(-1f, 1f)
        }
        t.clippingInput = clipCount > 0 && clipCount > n / 1000
        t.bypassBlend = bypassBlend

        // Spectrum and decimated waveform from the output mix. Skipped while the app is in
        // the background (visualizerActive = false): the audio thread does no FFT for an
        // invisible screen, and the UI resumes from fresh buffers when it comes back.
        if (visualizerActive) {
            for (i in 0 until n) {
                val m = 0.5f * (outL[i] + outR[i])
                spectRing[spectPos++] = m
                if (spectPos >= FFT_SIZE) {
                    spectPos = 0
                    computeSpectrum()
                }
                waveDecim++
                if (waveDecim >= 60) {
                    waveDecim = 0
                    waveRing[wavePos++] = m.coerceIn(-1f, 1f)
                    if (wavePos >= WAVE_POINTS) {
                        wavePos = 0
                        val dst = if (wavePublished == 0) waveB else waveA
                        System.arraycopy(waveRing, 0, dst, 0, WAVE_POINTS)
                        wavePublished = 1 - wavePublished
                        waveSeq++
                    }
                }
            }
        }
    }

    private fun computeSpectrum() {
        // Ring may start anywhere; copy chronologically starting at spectPos (which is 0 after wrap).
        for (i in 0 until FFT_SIZE) fftIn[i] = spectRing[i]
        // fftIn is separate from the FFT working buffers: the input is reordered in place.
        fft.powerSpectrum(fftIn, fftWindow, fftRe, fftIm, fftPower)
        val dst = if (spectrumPublished == 0) spectrumB else spectrumA
        val norm = 1f / (FFT_SIZE * FFT_SIZE * 0.25f)
        for (k in 0 until SPECTRUM_BANDS) {
            val lo = spectBandLo[k]; val hi = spectBandHi[k]
            var acc = 0f
            var cnt = 0
            for (b in lo until hi) { acc += fftPower[b]; cnt++ }
            val mean = acc / max(1, cnt) * norm
            val db = 10f * log10(max(mean, 1e-12f))
            dst[k] = DspMath.clamp((db + 78f) / 66f, 0f, 1f)
        }
        spectrumPublished = 1 - spectrumPublished
        spectrumSeq++
    }

    private fun finishBlock(n: Int, startNanos: Long) {
        hasRendered = true
        val blockNanos = System.nanoTime() - startNanos
        avgBlockNanos = if (avgBlockNanos == 0f) blockNanos.toFloat() else avgBlockNanos * 0.9f + blockNanos * 0.1f
        telemetry.lastBlockNanos = blockNanos
        telemetry.avgBlockNanos = avgBlockNanos
        blockCounter++
        telemetry.blocks = blockCounter
        timeSec += n.toFloat() / sampleRate
        telemetry.timeSec = timeSec
    }
}
