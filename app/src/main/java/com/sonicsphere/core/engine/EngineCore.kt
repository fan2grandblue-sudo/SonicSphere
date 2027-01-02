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
import com.sonicsphere.core.atmosphere.AtmosphereLibrary
import com.sonicsphere.core.atmosphere.AtmosphereMixer
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.stage.SpatialStageV023
import com.sonicsphere.core.stage.MusicSpatialStageV025
import com.sonicsphere.core.stage.SpatialDirectiveV025
import com.sonicsphere.core.stage.SpatialDirectiveV026
import com.sonicsphere.core.stage.MusicSpatialStageV026
import com.sonicsphere.core.stage.StageTelemetryV026
import com.sonicsphere.core.stage.SpatialDirectiveV027
import com.sonicsphere.core.stage.SpatialDirectiveV028
import com.sonicsphere.core.stage.MusicSpatialStageV027
import com.sonicsphere.core.stage.MusicSpatialStageV028
import com.sonicsphere.core.stage.StageTelemetryV027
import com.sonicsphere.core.stage.StageTelemetryV028
import com.sonicsphere.core.stage.SpatialDirectiveV029
import com.sonicsphere.core.stage.MusicSpatialStageV029
import com.sonicsphere.core.stage.StageTelemetryV029
import com.sonicsphere.core.stage.SpatialDirectiveV030
import com.sonicsphere.core.stage.MusicSpatialStageV030
import com.sonicsphere.core.stage.StageTelemetryV030
import com.sonicsphere.core.stage.SpatialDirectiveV031
import com.sonicsphere.core.stage.MusicSpatialStageV031
import com.sonicsphere.core.stage.StageTelemetryV031
import com.sonicsphere.core.stage.SpatialDirectiveV032
import com.sonicsphere.core.stage.MusicSpatialStageV032
import com.sonicsphere.core.stage.StageTelemetryV032
import com.sonicsphere.core.stage.SpatialDirectiveV033
import com.sonicsphere.core.stage.MusicSpatialStageV033
import com.sonicsphere.core.stage.StageTelemetryV033
import com.sonicsphere.core.stage.SpatialDirectiveV034
import com.sonicsphere.core.stage.MusicSpatialStageV034
import com.sonicsphere.core.stage.StageTelemetryV034
import com.sonicsphere.core.stage.LookaheadProfileV034
import com.sonicsphere.core.stage.LookaheadCueV034
import com.sonicsphere.core.stage.LookaheadStatsV034
import com.sonicsphere.core.stage.LookaheadBufferV034
import com.sonicsphere.core.stage.FutureFeatureAnalyzerV034
import com.sonicsphere.core.stage.SpatialDirectiveV035
import com.sonicsphere.core.stage.MusicSpatialStageV035
import com.sonicsphere.core.stage.MusicSpatialStageV036
import com.sonicsphere.core.stage.MusicSpatialStageV037
import com.sonicsphere.core.stage.MusicSpatialStageV038
import com.sonicsphere.core.stage.MusicSpatialStageV039
import com.sonicsphere.core.stage.MusicSpatialStageV040
import com.sonicsphere.core.stage.MusicSpatialStageV041
import com.sonicsphere.core.stage.MusicSpatialStageV042
import com.sonicsphere.core.stage.StageTelemetryV035
import com.sonicsphere.core.stage.LookaheadProfileV035
import com.sonicsphere.core.stage.LookaheadCueV035
import com.sonicsphere.core.stage.LookaheadStatsV035
import com.sonicsphere.core.stage.LookaheadBufferV035
import com.sonicsphere.core.stage.FutureFeatureAnalyzerV035
import com.sonicsphere.core.stage.SpatialStageV024
import com.sonicsphere.core.stage.StageBus
import com.sonicsphere.core.stage.StageTelemetryV025
import com.sonicsphere.core.dsp.Widener
import com.sonicsphere.core.spatial.AmbisonicsUnit
import com.sonicsphere.core.spatial.ImmersiveUnit
import com.sonicsphere.core.spatial.OrbitTrajectory
import com.sonicsphere.core.spatial.SpatialPose
import com.sonicsphere.core.spatial.SpatialUnit
import java.util.Arrays
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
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
    // v0.14 diagnostics: correlate audible perturbations with engine operations.
    /** Number of compiled plans applied to the graph (any plan change). */
    @Volatile var planSwaps: Long = 0L
    /** Number of fade-out/fade-in swaps (output-path changes: bypass or loudness match). */
    @Volatile var swapFades: Long = 0L
    /** Number of limiter resets caused by a swap fade. */
    @Volatile var limiterResets: Long = 0L
    /** Longest single render block since reset (ns). */
    @Volatile var maxBlockNanos: Long = 0L
    // v0.20 atmosphere diagnostics (read by EngineHub outside the audio thread, control rate).
    /** Number of rendered blocks with the atmosphere bus active since reset. */
    @Volatile var atmoBlocks: Long = 0L
    /** Number of atmosphere-active blocks where the final limiter applied > 0.05 dB. */
    @Volatile var atmoLimiterBlocks: Long = 0L
    /** Textures that actually contributed (bit mask) in the last atmosphere-active block. */
    @Volatile var atmoRenderedMask: Int = 0
    /** RMS of the rendered atmosphere bus (bed + room wet + event) in the last block. */
    @Volatile var atmoBedRms: Float = 0f
    /** Peak of the rendered atmosphere bus in the last block (linear FS). */
    @Volatile var atmoBedPeak: Float = 0f
    /** Music peak (pre-atmosphere) in the last active block. */
    @Volatile var atmoMusicPeak: Float = 0f
    /** Final output peak (post-limiter) in the last active block. */
    @Volatile var atmoOutPeak: Float = 0f
    /** Current gentle music duck applied to make room for the bed (dB, <= 0). */
    @Volatile var atmoDuckDb: Float = 0f
    /** Limiter gain reduction of the last atmosphere-active block (dB). */
    @Volatile var atmoLimiterGrDb: Float = 0f
    /** System.nanoTime() of the last atmosphere-active block. */
    @Volatile var atmoLastBlockNanos: Long = 0L
    // v0.23 Cinematic stage bus diagnostics (control-thread snapshot of the audio thread).
    /** Blocks where the v0.23 stage bus was enabled and rendered. */
    @Volatile var stageBlocks: Long = 0L
    /** Blocks where the final limiter applied > 0.05 dB while the stage bus was active. */
    @Volatile var stageLimiterBlocks: Long = 0L
    /** RMS of the rendered stage bus (dry cues + single reverb return) in the last block. */
    @Volatile var stageBedRms: Float = 0f
    @Volatile var stageBedPeak: Float = 0f
    @Volatile var stageMusicPeak: Float = 0f
    @Volatile var stageOutPeak: Float = 0f
    /** Bounded music duck applied for the stage bus (dB, <= 0). */
    @Volatile var stageDuckDb: Float = 0f
    @Volatile var stageLimiterGrDb: Float = 0f
    @Volatile var stageActiveVoices: Int = 0
    @Volatile var stageLastBlockNanos: Long = 0L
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

    /** v0.17 hand-off from the control thread: target levels (copy) + enabled flag. */
    data class AtmosphereUpdate(val enabled: Boolean, val levels: FloatArray?, val bedCap: Float = 0f, val style: AtmosphereStyle? = null)
    private data class AtmosphereEventRequest(val kind: Int, val gain: Float)
    private data class AtmosphereSphereRequest(val kind: Int, val gain: Float)
    private data class StageUpdate(val enabled: Boolean, val style: AtmosphereStyle?)

    /** v0.17 diagnostics for tests. */
    val atmosphereMixerEnabled: Boolean get() = atmosphereMixer.isEnabled
    val atmosphereProcessedBlocks: Long get() = atmosphereMixer.processedBlocks
    // v0.20 diagnostics (control thread reads snapshots; no allocation on the audio thread).
    fun atmosphereRenderedMask(): Int = atmosphereMixer.renderedMaskCopy()
    fun atmosphereActiveEventKind(): Int = atmosphereMixer.activeEventKind()
    fun atmosphereLastEventKind(): Int = atmosphereMixer.lastEventKind()
    fun atmosphereEventsPlayed(): Long = atmosphereMixer.eventsPlayed
    fun atmosphereEventsCompleted(): Long = atmosphereMixer.eventsCompletedCount()
    fun atmosphereLastBlockRms(): Float = atmosphereMixer.lastBlockRms()
    fun atmosphereLastBlockPeak(): Float = atmosphereMixer.lastBlockPeak()
    fun atmosphereCopyTargetMix(dest: FloatArray): Int = atmosphereMixer.copyTargetMix(dest)
    fun atmosphereCopySmoothMix(dest: FloatArray): Int = atmosphereMixer.copySmoothMix(dest)
    fun atmosphereStyle(): AtmosphereStyle? = atmosphereMixer.style()
    // v0.21 spherical propagation layer.
    fun atmosphereActiveSphereKind(): Int = atmosphereMixer.activeSphereKind()
    fun atmosphereLastSphereKind(): Int = atmosphereMixer.lastSphereKind()
    fun atmosphereSpheresPlayed(): Long = atmosphereMixer.spheresPlayedCount()
    fun atmosphereSpheresCompleted(): Long = atmosphereMixer.spheresCompletedCount()
    // v0.23 stage bus diagnostics.
    val stageBusEnabled: Boolean get() = stage.isEnabled
    fun stageBusStyle(): AtmosphereStyle? = stage.style()
    fun stageRenderedSoundMask(): Int = stage.renderedSoundMask()
    fun stageLastSoundKind(): Int = stage.lastSoundKind()
    fun stageLastMovementKind(): Int = stage.lastMovementKind()
    fun stageCuesPlayed(): Long = stage.cuesPlayedCount()
    fun stageCuesCompleted(): Long = stage.cuesCompletedCount()
    fun stageCuesDropped(): Long = stage.cuesDroppedCount()
    fun stageLastBlockRms(): Float = stage.lastBlockRms()
    fun stageLastBlockPeak(): Float = stage.lastBlockPeak()
    // v0.24 stage diagnostics (0 in legacy v0.23 mode: the v0.23 engine had no explicit spatial gain).
    val stageLegacyV023: Boolean get() = legacyStageV023
    fun stageSpatialGainRequested(): Float = (stage as? SpatialStageV024)?.lastSpatialGainRequested() ?: 0f
    fun stageSpatialGainApplied(): Float = (stage as? SpatialStageV024)?.lastSpatialGainApplied() ?: 0f
    fun stageSpatialEnergyPct(): Float = (stage as? SpatialStageV024)?.lastSpatialEnergyPct() ?: 0f
    fun stagePanSwing(): Float = (stage as? SpatialStageV024)?.lastPanSwing() ?: 0f
    fun stageExcursion(): Float = (stage as? SpatialStageV024)?.lastExcursion() ?: 0f
    fun stageMaxIldDb(): Float = (stage as? SpatialStageV024)?.lastMaxIldDb() ?: 0f
    fun stageBalanceDb(): Float = (stage as? SpatialStageV024)?.lastBalanceDb() ?: 0f

    // ---- v0.25 music spatial stage (SMART 3 identities): the music signal itself is processed.
    /** Latest directive pushed by the control thread (volatile hand-off, immutable). */
    @Volatile private var musicSpatialPending: SpatialDirectiveV025? = null
    private val musicStage = MusicSpatialStageV025(sampleRate, maxFrames)

    /** Control thread: sets the v0.25 music spatial directive (null or inactive = exact passthrough). */
    fun setMusicSpatial(d: SpatialDirectiveV025?) {
        musicSpatialPending = d
    }

    val musicSpatialActive: Boolean get() = musicStage.isActive
    fun musicSpatialBlocks(): Long = musicStage.blocksProcessed()
    fun musicSpatialGuardianReductions(): Long = musicStage.guardianReductionCount()
    fun musicSpatialNeutralBlocks(): Long = musicStage.neutralBlockCount()

    /** Control thread: snapshot of the v0.25 music stage telemetry (copies the sample snapshot). */
    fun musicSpatialTelemetry(): StageTelemetryV025 = musicStage.telemetry()

    // ---- v0.26 music spatial stage (TRUE 3D perception: binaural field, persistent dry centre).
    @Volatile private var musicSpatialV026Pending: SpatialDirectiveV026? = null
    private val musicStageV026 = MusicSpatialStageV026(sampleRate, maxFrames)

    /** Control thread: sets the v0.26 music spatial directive (null or inactive = exact passthrough). */
    fun setMusicSpatialV026(d: SpatialDirectiveV026?) {
        musicSpatialV026Pending = d
    }

    val musicSpatialV026Active: Boolean get() = musicStageV026.isActive
    fun musicSpatialV026Blocks(): Long = musicStageV026.blocksProcessed()
    fun musicSpatialV026GuardianReductions(): Long = musicStageV026.guardianReductionCount()
    fun musicSpatialV026NeutralBlocks(): Long = musicStageV026.neutralBlockCount()

    /** Control thread: snapshot of the v0.26 music stage telemetry (copies the sample snapshot). */
    fun musicSpatialTelemetryV026(): StageTelemetryV026 = musicStageV026.telemetry()

    // ---- v0.27 music spatial stage (Unified Intelligent Spatial Engine: existing spatial engines
    // driven on the whole bass-free music, real wet/dry mix, bass independent).
    @Volatile private var musicSpatialV027Pending: SpatialDirectiveV027? = null
    private val musicStageV027 = MusicSpatialStageV027(sampleRate, maxFrames)

    /** Control thread: sets the v0.27 music spatial directive (null or inactive = exact passthrough). */
    fun setMusicSpatialV027(d: SpatialDirectiveV027?) {
        musicSpatialV027Pending = d
    }

    val musicSpatialV027Active: Boolean get() = musicStageV027.isActive
    fun musicSpatialV027Blocks(): Long = musicStageV027.blocksProcessed()
    fun musicSpatialV027GuardianReductions(): Long = musicStageV027.guardianReductionCount()
    fun musicSpatialV027NeutralBlocks(): Long = musicStageV027.neutralBlockCount()

    /** Control thread: snapshot of the v0.27 music stage telemetry (copies the sample snapshot). */
    fun musicSpatialTelemetryV027(): StageTelemetryV027 = musicStageV027.telemetry()

    // ---- v0.28 music spatial stage (Audible Spatialization Breakthrough: same 180 Hz bass split
    // and existing engines, full-strength HRTF orbit, explicit side-boost width stage, bass independent).
    @Volatile private var musicSpatialV028Pending: SpatialDirectiveV028? = null
    private val musicStageV028 = MusicSpatialStageV028(sampleRate, maxFrames)

    /** Control thread: sets the v0.28 music spatial directive (null or inactive = exact passthrough). */
    fun setMusicSpatialV028(d: SpatialDirectiveV028?) {
        musicSpatialV028Pending = d
    }

    val musicSpatialV028Active: Boolean get() = musicStageV028.isActive
    fun musicSpatialV028Blocks(): Long = musicStageV028.blocksProcessed()
    fun musicSpatialV028GuardianReductions(): Long = musicStageV028.guardianReductionCount()
    fun musicSpatialV028NeutralBlocks(): Long = musicStageV028.neutralBlockCount()

    /** Control thread: snapshot of the v0.28 music stage telemetry (copies the sample snapshot). */
    fun musicSpatialTelemetryV028(): StageTelemetryV028 = musicStageV028.telemetry()

    // ---- v0.29 music spatial stage (Audio Stability & Musical Intelligence: same 180 Hz bass split
    // and existing engines, no clamp / whole-mix peak trim in the stage, tail-preserving reverb,
    // gesture director driven by the v0.29 musical state).
    @Volatile private var musicSpatialV029Pending: SpatialDirectiveV029? = null
    private val musicStageV029 = MusicSpatialStageV029(sampleRate, maxFrames)

    /** Control thread: sets the v0.29 music spatial directive (null or inactive = exact passthrough). */
    fun setMusicSpatialV029(d: SpatialDirectiveV029?) {
        musicSpatialV029Pending = d
    }

    val musicSpatialV029Active: Boolean get() = musicStageV029.isActive
    fun musicSpatialV029Blocks(): Long = musicStageV029.blocksProcessed()
    fun musicSpatialV029PeakOverUnityBlocks(): Long = musicStageV029.peakOverUnityBlockCount()
    fun musicSpatialV029NeutralBlocks(): Long = musicStageV029.neutralBlockCount()

    /** Control thread: snapshot of the v0.29 music stage telemetry (copies the sample snapshot). */
    fun musicSpatialTelemetryV029(): StageTelemetryV029 = musicStageV029.telemetry()

    // ---- v0.30 music spatial stage (Spatial Restoration: symmetric zero-centred gestures, third
    // air layer, controllable reverb room, slow/gentle level control, bass 0 dB).
    @Volatile private var musicSpatialV030Pending: SpatialDirectiveV030? = null
    private val musicStageV030 = MusicSpatialStageV030(sampleRate, maxFrames)
    @Volatile private var musicSpatialV031Pending: SpatialDirectiveV031? = null
    private val musicStageV031 = MusicSpatialStageV031(sampleRate, maxFrames)
    @Volatile private var musicSpatialV032Pending: SpatialDirectiveV032? = null
    private val musicStageV032 = MusicSpatialStageV032(sampleRate, maxFrames)
    @Volatile private var musicSpatialV033Pending: SpatialDirectiveV033? = null
    private val musicStageV033 = MusicSpatialStageV033(sampleRate, maxFrames)
    @Volatile private var musicSpatialV034Pending: SpatialDirectiveV034? = null
    private val musicStageV034 = MusicSpatialStageV034(sampleRate, maxFrames)
    @Volatile private var musicSpatialV035Pending: SpatialDirectiveV035? = null
    private val musicStageV035 = MusicSpatialStageV035(sampleRate, maxFrames)
    @Volatile private var musicSpatialV036Pending: SpatialDirectiveV035? = null
    private val musicStageV036 = MusicSpatialStageV036(sampleRate, maxFrames)
    fun setMusicSpatialV036(d: SpatialDirectiveV035?) { musicSpatialV036Pending = d }
    val musicSpatialV036Active: Boolean get() = musicStageV036.isActive
    fun musicSpatialV036Blocks(): Long = musicStageV036.blocksProcessed()
    fun musicSpatialV036PeakOverUnityBlocks(): Long = musicStageV036.peakOverUnityBlockCount()
    fun musicSpatialV036NeutralBlocks(): Long = musicStageV036.neutralBlockCount()
    fun musicSpatialTelemetryV036(): StageTelemetryV035 = musicStageV036.telemetry()
    fun musicSpatialV036LastPreLimiterPeak(): Float = musicStageV036.lastPreLimiterPeak()
    fun musicSpatialV036LastFinalBalanceDb(): Float = musicStageV036.lastFinalBalanceDb()
    fun musicSpatialV036LastWetBalanceDb(): Float = musicStageV036.lastWetBalanceDb()

    // ---- v0.37: spatial restoration + bass-bus look-ahead limiting + immediate SMART startup.
    @Volatile private var musicSpatialV037Pending: SpatialDirectiveV035? = null
    private val musicStageV037 = MusicSpatialStageV037(sampleRate, maxFrames)
    fun setMusicSpatialV037(d: SpatialDirectiveV035?) { musicSpatialV037Pending = d }
    val musicSpatialV037Active: Boolean get() = musicStageV037.isActive
    fun musicSpatialV037Blocks(): Long = musicStageV037.blocksProcessed()
    fun musicSpatialV037PeakOverUnityBlocks(): Long = musicStageV037.peakOverUnityBlockCount()
    fun musicSpatialV037NeutralBlocks(): Long = musicStageV037.neutralBlockCount()
    fun musicSpatialTelemetryV037(): StageTelemetryV035 = musicStageV037.telemetry()
    fun musicSpatialV037LastPreLimiterPeak(): Float = musicStageV037.lastPreLimiterPeak()
    fun musicSpatialV037LastFinalBalanceDb(): Float = musicStageV037.lastFinalBalanceDb()
    fun musicSpatialV037LastWetBalanceDb(): Float = musicStageV037.lastWetBalanceDb()
    fun musicSpatialV037LowLimiterActivePct(): Float = musicStageV037.lowLimiterActivePct()
    fun musicSpatialV037LowLimiterMaxRedDb(): Float = musicStageV037.lowLimiterMaxRedDb()
    fun musicSpatialV037LowLimiterMeanDb(): Float = musicStageV037.lowLimiterMeanDb()

    // ---- v0.38: corrected stage (honest ITD/activity, movement-aware balance gate, bass kept)
    @Volatile private var musicSpatialV038Pending: SpatialDirectiveV035? = null
    private val musicStageV038 = MusicSpatialStageV038(sampleRate, maxFrames)
    fun setMusicSpatialV038(d: SpatialDirectiveV035?) { musicSpatialV038Pending = d }
    val musicSpatialV038Active: Boolean get() = musicStageV038.isActive
    fun musicSpatialV038Blocks(): Long = musicStageV038.blocksProcessed()
    fun musicSpatialV038PeakOverUnityBlocks(): Long = musicStageV038.peakOverUnityBlockCount()
    fun musicSpatialV038NeutralBlocks(): Long = musicStageV038.neutralBlockCount()
    fun musicSpatialTelemetryV038(): StageTelemetryV035 = musicStageV038.telemetry()
    fun musicSpatialV038LastPreLimiterPeak(): Float = musicStageV038.lastPreLimiterPeak()
    fun musicSpatialV038LastFinalBalanceDb(): Float = musicStageV038.lastFinalBalanceDb()
    fun musicSpatialV038LastWetBalanceDb(): Float = musicStageV038.lastWetBalanceDb()
    fun musicSpatialV038LowLimiterActivePct(): Float = musicStageV038.lowLimiterActivePct()
    fun musicSpatialV038LowLimiterMaxRedDb(): Float = musicStageV038.lowLimiterMaxRedDb()
    fun musicSpatialV038LowLimiterMeanDb(): Float = musicStageV038.lowLimiterMeanDb()
    fun musicSpatialV038LastItdUs(): Float = musicStageV038.lastItdUs()
    fun musicSpatialV038TpGuardTouchedPct(): Float = musicStageV038.truePeakGuardTouchedPct()
    fun musicSpatialV038LastBalanceGate(): Float = musicStageV038.lastBalanceGate()

    // ---- v0.39: JIT-compiled stage (process split), local bass coordination, movement-aware bias.
    @Volatile private var musicSpatialV039Pending: SpatialDirectiveV035? = null
    private val musicStageV039 = MusicSpatialStageV039(sampleRate, maxFrames)
    fun setMusicSpatialV039(d: SpatialDirectiveV035?) { musicSpatialV039Pending = d }
    val musicSpatialV039Active: Boolean get() = musicStageV039.isActive
    fun musicSpatialV039Blocks(): Long = musicStageV039.blocksProcessed()
    fun musicSpatialV039PeakOverUnityBlocks(): Long = musicStageV039.peakOverUnityBlockCount()
    fun musicSpatialV039NeutralBlocks(): Long = musicStageV039.neutralBlockCount()
    fun musicSpatialTelemetryV039(): StageTelemetryV035 = musicStageV039.telemetry()
    fun musicSpatialV039LastPreLimiterPeak(): Float = musicStageV039.lastPreLimiterPeak()
    fun musicSpatialV039LastFinalBalanceDb(): Float = musicStageV039.lastFinalBalanceDb()
    fun musicSpatialV039LastWetBalanceDb(): Float = musicStageV039.lastWetBalanceDb()
    fun musicSpatialV039LowLimiterActivePct(): Float = musicStageV039.lowLimiterActivePct()
    fun musicSpatialV039LowLimiterMaxRedDb(): Float = musicStageV039.lowLimiterMaxRedDb()
    fun musicSpatialV039LowLimiterMeanDb(): Float = musicStageV039.lowLimiterMeanDb()
    fun musicSpatialV039LastItdUs(): Float = musicStageV039.lastItdUs()
    fun musicSpatialV039TpGuardTouchedPct(): Float = musicStageV039.truePeakGuardTouchedPct()
    fun musicSpatialV039LastBalanceGate(): Float = musicStageV039.lastBalanceGate()
    fun musicSpatialV039LastBalanceMove(): Float = musicStageV039.lastBalanceMove()

    // ---- v0.40: pan-aware side boost, onset-selective low limiter, contextual spatial grammar.
    @Volatile private var musicSpatialV040Pending: SpatialDirectiveV035? = null
    private val musicStageV040 = MusicSpatialStageV040(sampleRate, maxFrames)
    fun setMusicSpatialV040(d: SpatialDirectiveV035?) { musicSpatialV040Pending = d }
    val musicSpatialV040Active: Boolean get() = musicStageV040.isActive
    fun musicSpatialV040Blocks(): Long = musicStageV040.blocksProcessed()
    fun musicSpatialV040PeakOverUnityBlocks(): Long = musicStageV040.peakOverUnityBlockCount()
    fun musicSpatialV040NeutralBlocks(): Long = musicStageV040.neutralBlockCount()
    fun musicSpatialTelemetryV040(): StageTelemetryV035 = musicStageV040.telemetry()
    fun musicSpatialV040LastPreLimiterPeak(): Float = musicStageV040.lastPreLimiterPeak()
    fun musicSpatialV040LastFinalBalanceDb(): Float = musicStageV040.lastFinalBalanceDb()
    fun musicSpatialV040LastWetBalanceDb(): Float = musicStageV040.lastWetBalanceDb()
    fun musicSpatialV040LowLimiterActivePct(): Float = musicStageV040.lowLimiterActivePct()
    fun musicSpatialV040LowLimiterMaxRedDb(): Float = musicStageV040.lowLimiterMaxRedDb()
    fun musicSpatialV040LowLimiterMeanDb(): Float = musicStageV040.lowLimiterMeanDb()
    fun musicSpatialV040LastItdUs(): Float = musicStageV040.lastItdUs()
    fun musicSpatialV040TpGuardTouchedPct(): Float = musicStageV040.truePeakGuardTouchedPct()
    fun musicSpatialV040LastBalanceGate(): Float = musicStageV040.lastBalanceGate()
    fun musicSpatialV040LastBalanceMove(): Float = musicStageV040.lastBalanceMove()
    fun musicSpatialV040LastSidePanScale(): Float = musicStageV040.lastSidePanScale()
    fun musicSpatialV040LastSourcePanDb(): Float = musicStageV040.lastSourcePanDb()

    // ---- v0.41: balance-neutral dry core, single engine-bias compensator, bus instrumentation.
    @Volatile private var musicSpatialV041Pending: SpatialDirectiveV035? = null
    private val musicStageV041 = MusicSpatialStageV041(sampleRate, maxFrames)
    fun setMusicSpatialV041(d: SpatialDirectiveV035?) { musicSpatialV041Pending = d }
    val musicSpatialV041Active: Boolean get() = musicStageV041.isActive
    fun musicSpatialV041Blocks(): Long = musicStageV041.blocksProcessed()
    fun musicSpatialV041PeakOverUnityBlocks(): Long = musicStageV041.peakOverUnityBlockCount()
    fun musicSpatialV041NeutralBlocks(): Long = musicStageV041.neutralBlockCount()
    fun musicSpatialTelemetryV041(): StageTelemetryV035 = musicStageV041.telemetry()
    fun musicSpatialV041LastPreLimiterPeak(): Float = musicStageV041.lastPreLimiterPeak()
    fun musicSpatialV041LastFinalBalanceDb(): Float = musicStageV041.lastFinalBalanceDb()
    fun musicSpatialV041LastWetBalanceDb(): Float = musicStageV041.lastWetBalanceDb()
    fun musicSpatialV041LowLimiterActivePct(): Float = musicStageV041.lowLimiterActivePct()
    fun musicSpatialV041LowLimiterMaxRedDb(): Float = musicStageV041.lowLimiterMaxRedDb()
    fun musicSpatialV041LowLimiterMeanDb(): Float = musicStageV041.lowLimiterMeanDb()
    fun musicSpatialV041LastItdUs(): Float = musicStageV041.lastItdUs()
    fun musicSpatialV041TpGuardTouchedPct(): Float = musicStageV041.truePeakGuardTouchedPct()
    fun musicSpatialV041TpGuardActivePct(): Float = musicStageV041.telemetry().truePeakGuardActivePct
    fun musicSpatialV041LastBalanceGate(): Float = musicStageV041.lastBalanceGate()
    fun musicSpatialV041LastBalanceMove(): Float = musicStageV041.lastBalanceMove()
    fun musicSpatialV041LastSidePanScale(): Float = musicStageV041.lastSidePanScale()
    fun musicSpatialV041LastSourcePanDb(): Float = musicStageV041.lastSourcePanDb()
    fun musicSpatialV041LastLearnWeight(): Float = musicStageV041.lastLearnWeightBus()
    fun musicSpatialV041FrozenBlocks(): Long = musicStageV041.lastBalanceFrozenBlocks()
    fun musicSpatialV041InL2(): Double = musicStageV041.lastInBusL2(); fun musicSpatialV041InR2(): Double = musicStageV041.lastInBusR2()
    fun musicSpatialV041LowSplitL2(): Double = musicStageV041.lastLowSplitL2(); fun musicSpatialV041LowSplitR2(): Double = musicStageV041.lastLowSplitR2()
    fun musicSpatialV041DryL2(): Double = musicStageV041.lastDryL2(); fun musicSpatialV041DryR2(): Double = musicStageV041.lastDryR2()
    fun musicSpatialV041WetSumL2(): Double = musicStageV041.lastWetSumL2(); fun musicSpatialV041WetSumR2(): Double = musicStageV041.lastWetSumR2()
    fun musicSpatialV041SpatialL2(): Double = musicStageV041.lastSpatialMixL2(); fun musicSpatialV041SpatialR2(): Double = musicStageV041.lastSpatialMixR2()
    fun musicSpatialV041RestPreLimL2(): Double = musicStageV041.lastRestPreLimL2(); fun musicSpatialV041RestPreLimR2(): Double = musicStageV041.lastRestPreLimR2()
    fun musicSpatialV041LowPreLimL2(): Double = musicStageV041.lastLowPreLimL2(); fun musicSpatialV041LowPreLimR2(): Double = musicStageV041.lastLowPreLimR2()
    fun musicSpatialV041LowPostLimL2(): Double = musicStageV041.lastLowPostLimL2(); fun musicSpatialV041LowPostLimR2(): Double = musicStageV041.lastLowPostLimR2()
    fun musicSpatialV041RestPostLimL2(): Double = musicStageV041.lastRestPostLimL2(); fun musicSpatialV041RestPostLimR2(): Double = musicStageV041.lastRestPostLimR2()
    fun musicSpatialV041PreGuardL2(): Double = musicStageV041.lastPreGuardL2(); fun musicSpatialV041PreGuardR2(): Double = musicStageV041.lastPreGuardR2()
    fun musicSpatialV041FinalOutL2(): Double = musicStageV041.lastFinalOutL2(); fun musicSpatialV041FinalOutR2(): Double = musicStageV041.lastFinalOutR2()
    fun startMusicSpatialV041Capture(blocks: Int) = musicStageV041.startCaptureV041(blocks)
    fun stopMusicSpatialV041Capture() = musicStageV041.stopCaptureV041()

    // ---- v0.42: azBias removed (focus at source), whole-mix M/S morph removed, no gesture side lift, bus instrumentation.
    @Volatile private var musicSpatialV042Pending: SpatialDirectiveV035? = null
    private val musicStageV042 = MusicSpatialStageV042(sampleRate, maxFrames)
    fun setMusicSpatialV042(d: SpatialDirectiveV035?) { musicSpatialV042Pending = d }
    val musicSpatialV042Active: Boolean get() = musicStageV042.isActive
    fun musicSpatialV042Blocks(): Long = musicStageV042.blocksProcessed()
    fun musicSpatialV042PeakOverUnityBlocks(): Long = musicStageV042.peakOverUnityBlockCount()
    fun musicSpatialV042NeutralBlocks(): Long = musicStageV042.neutralBlockCount()
    fun musicSpatialTelemetryV042(): StageTelemetryV035 = musicStageV042.telemetry()
    fun musicSpatialV042LastPreLimiterPeak(): Float = musicStageV042.lastPreLimiterPeak()
    fun musicSpatialV042LastFinalBalanceDb(): Float = musicStageV042.lastFinalBalanceDb()
    fun musicSpatialV042LastWetBalanceDb(): Float = musicStageV042.lastWetBalanceDb()
    fun musicSpatialV042LowLimiterActivePct(): Float = musicStageV042.lowLimiterActivePct()
    fun musicSpatialV042LowLimiterMaxRedDb(): Float = musicStageV042.lowLimiterMaxRedDb()
    fun musicSpatialV042LowLimiterMeanDb(): Float = musicStageV042.lowLimiterMeanDb()
    fun musicSpatialV042LastItdUs(): Float = musicStageV042.lastItdUs()
    fun musicSpatialV042TpGuardTouchedPct(): Float = musicStageV042.truePeakGuardTouchedPct()
    fun musicSpatialV042TpGuardActivePct(): Float = musicStageV042.telemetry().truePeakGuardActivePct
    fun musicSpatialV042LastBalanceGate(): Float = musicStageV042.lastBalanceGate()
    fun musicSpatialV042LastBalanceMove(): Float = musicStageV042.lastBalanceMove()
    fun musicSpatialV042LastSidePanScale(): Float = musicStageV042.lastSidePanScale()
    fun musicSpatialV042LastSourcePanDb(): Float = musicStageV042.lastSourcePanDb()
    fun musicSpatialV042LastLearnWeight(): Float = musicStageV042.lastLearnWeightBus()
    fun musicSpatialV042FrozenBlocks(): Long = musicStageV042.lastBalanceFrozenBlocks()
    fun musicSpatialV042InL2(): Double = musicStageV042.lastInBusL2(); fun musicSpatialV042InR2(): Double = musicStageV042.lastInBusR2()
    fun musicSpatialV042LowSplitL2(): Double = musicStageV042.lastLowSplitL2(); fun musicSpatialV042LowSplitR2(): Double = musicStageV042.lastLowSplitR2()
    fun musicSpatialV042DryL2(): Double = musicStageV042.lastDryL2(); fun musicSpatialV042DryR2(): Double = musicStageV042.lastDryR2()
    fun musicSpatialV042WetSumL2(): Double = musicStageV042.lastWetSumL2(); fun musicSpatialV042WetSumR2(): Double = musicStageV042.lastWetSumR2()
    fun musicSpatialV042SpatialL2(): Double = musicStageV042.lastSpatialMixL2(); fun musicSpatialV042SpatialR2(): Double = musicStageV042.lastSpatialMixR2()
    fun musicSpatialV042RestPreLimL2(): Double = musicStageV042.lastRestPreLimL2(); fun musicSpatialV042RestPreLimR2(): Double = musicStageV042.lastRestPreLimR2()
    fun musicSpatialV042LowPreLimL2(): Double = musicStageV042.lastLowPreLimL2(); fun musicSpatialV042LowPreLimR2(): Double = musicStageV042.lastLowPreLimR2()
    fun musicSpatialV042LowPostLimL2(): Double = musicStageV042.lastLowPostLimL2(); fun musicSpatialV042LowPostLimR2(): Double = musicStageV042.lastLowPostLimR2()
    fun musicSpatialV042RestPostLimL2(): Double = musicStageV042.lastRestPostLimL2(); fun musicSpatialV042RestPostLimR2(): Double = musicStageV042.lastRestPostLimR2()
    fun musicSpatialV042PreGuardL2(): Double = musicStageV042.lastPreGuardL2(); fun musicSpatialV042PreGuardR2(): Double = musicStageV042.lastPreGuardR2()
    fun musicSpatialV042FinalOutL2(): Double = musicStageV042.lastFinalOutL2(); fun musicSpatialV042FinalOutR2(): Double = musicStageV042.lastFinalOutR2()
    fun startMusicSpatialV042Capture(blocks: Int) = musicStageV042.startCaptureV042(blocks)
    fun stopMusicSpatialV042Capture() = musicStageV042.stopCaptureV042()

    /** v0.35: corrective spatial engine, unbiased balance, true-peak guard, streaming formats. */
    fun setMusicSpatialV035(d: SpatialDirectiveV035?) { musicSpatialV035Pending = d }
    val musicSpatialV035Active: Boolean get() = musicStageV035.isActive
    fun musicSpatialV035Blocks(): Long = musicStageV035.blocksProcessed()
    fun musicSpatialV035PeakOverUnityBlocks(): Long = musicStageV035.peakOverUnityBlockCount()
    fun musicSpatialV035NeutralBlocks(): Long = musicStageV035.neutralBlockCount()
    fun musicSpatialTelemetryV035(): StageTelemetryV035 = musicStageV035.telemetry()
    fun musicSpatialV035LastPreLimiterPeak(): Float = musicStageV035.lastPreLimiterPeak()
    fun musicSpatialV035LastFinalBalanceDb(): Float = musicStageV035.lastFinalBalanceDb()
    fun musicSpatialV035LastWetBalanceDb(): Float = musicStageV035.lastWetBalanceDb()

    /** v0.34: Predictive Spatial Engine, Adaptive Balance & True Lookahead stage. */
    fun setMusicSpatialV034(d: SpatialDirectiveV034?) {
        musicSpatialV034Pending = d
    }

    val musicSpatialV034Active: Boolean get() = musicStageV034.isActive
    fun musicSpatialV034Blocks(): Long = musicStageV034.blocksProcessed()
    fun musicSpatialV034PeakOverUnityBlocks(): Long = musicStageV034.peakOverUnityBlockCount()
    fun musicSpatialV034NeutralBlocks(): Long = musicStageV034.neutralBlockCount()
    fun musicSpatialTelemetryV034(): StageTelemetryV034 = musicStageV034.telemetry()
    fun musicSpatialV034LastPreLimiterPeak(): Float = musicStageV034.lastPreLimiterPeak()
    fun musicSpatialV034LastFinalBalanceDb(): Float = musicStageV034.lastFinalBalanceDb()
    fun musicSpatialV034LastWetBalanceDb(): Float = musicStageV034.lastWetBalanceDb()

    // ---- v0.34 true lookahead (external sources): fixed-delay circular buffer + future analyzer.
    // Audio thread: push captured block, pull the block delayed by D (D = 0 is bit-exact), feed the
    // analyzer with the captured samples that are still ahead of the output. Control thread only
    // reads stats / builds immutable cues (no allocation or I/O in the audio loop).
    private val lookaheadBuffer = LookaheadBufferV034(sampleRate, maxFrames, LookaheadProfileV034.OFF)
    private val futureAnalyzer = FutureFeatureAnalyzerV034(sampleRate)
    // ---- v0.35 lookahead (same fixed-delay ring, separate instance used when EngineHub drives V035)
    private val lookaheadBufferV35 = LookaheadBufferV035(sampleRate, maxFrames, LookaheadProfileV035.OFF)
    private val futureAnalyzerV35 = FutureFeatureAnalyzerV035(sampleRate)
    @Volatile private var lookaheadUseV35 = false
    @Volatile private var lookaheadResetRequestedV35 = false
    fun setLookaheadV035(profile: LookaheadProfileV035) { lookaheadUseV35 = true; lookaheadBufferV35.requestProfile(profile) }
    fun lookaheadFallbackV035() { lookaheadBufferV35.requestRealtimeFallback() }
    fun lookaheadRearmV035() { lookaheadBufferV35.requestRearm() }
    fun flushLookaheadV035() { lookaheadBufferV35.requestFlush(); lookaheadResetRequestedV35 = true }
    fun lookaheadStatsV035(): LookaheadStatsV035 = lookaheadBufferV35.stats()
    fun lookaheadCueV035(): LookaheadCueV035 {
        val st = lookaheadBufferV35.stats()
        val eff = if (st.state == "off") 0 else st.effectiveDelaySamples
        return futureAnalyzerV35.buildCue(st.pulledSamples, eff, st.futureBufferedMs.toInt(), sampleRate, eff == 0)
    }
    private val laL = FloatArray(maxFrames)
    private val laR = FloatArray(maxFrames)
    @Volatile private var lookaheadResetRequested = false

    /** Control thread: choose the lookahead delay profile (0 / 0.5 / 1 / 2 / 3 s). */
    fun setLookaheadV034(profile: LookaheadProfileV034) { lookaheadBuffer.requestProfile(profile) }
    /** Control thread: real-time fallback (low resources / capture loss); no audio cut. */
    fun lookaheadFallbackV034() { lookaheadBuffer.requestRealtimeFallback() }
    /** Control thread: re-enable the configured lookahead delay after a fallback. */
    fun lookaheadRearmV034() { lookaheadBuffer.requestRearm() }
    /** Control thread: drop buffered content (track change / seek) and continue in real time. */
    fun flushLookaheadV034() { lookaheadBuffer.requestFlush(); lookaheadResetRequested = true }
    fun lookaheadStatsV034(): LookaheadStatsV034 = lookaheadBuffer.stats()
    /** Control thread: immutable cue built from the buffered future samples (allocates). */
    fun lookaheadCueV034(): LookaheadCueV034 {
        val st = lookaheadBuffer.stats()
        val eff = if (st.state == "off") 0 else st.effectiveDelaySamples
        return futureAnalyzer.buildCue(st.pulledSamples, eff, st.futureBufferedMs.toInt(), sampleRate, eff == 0)
    }

    /** v0.33: Adaptive Stereo Balance, True Spatial Immersion & Audio Fidelity stage. */
    fun setMusicSpatialV033(d: SpatialDirectiveV033?) {
        musicSpatialV033Pending = d
    }

    val musicSpatialV033Active: Boolean get() = musicStageV033.isActive
    fun musicSpatialV033Blocks(): Long = musicStageV033.blocksProcessed()
    fun musicSpatialV033PeakOverUnityBlocks(): Long = musicStageV033.peakOverUnityBlockCount()
    fun musicSpatialV033NeutralBlocks(): Long = musicStageV033.neutralBlockCount()
    fun musicSpatialTelemetryV033(): StageTelemetryV033 = musicStageV033.telemetry()
    fun musicSpatialV033LastPreLimiterPeak(): Float = musicStageV033.lastPreLimiterPeak()
    fun musicSpatialV033LastWetGuardDb(): Float = musicStageV033.lastWetGuardDb()
    fun musicSpatialV033LastBassGuardGain(): Float = musicStageV033.lastBassGuardGain()
    fun musicSpatialV033LastBalanceCorrectionDb(): Float = musicStageV033.lastBalanceCorrectionDb()
    fun musicSpatialV033LastWetBalanceDb(): Float = musicStageV033.lastWetBalanceDb()
    fun musicSpatialV033LastRestLimiterMeanDb(): Float = musicStageV033.lastRestLimiterMeanDb()

    fun setMusicSpatialV032(d: SpatialDirectiveV032?) {
        musicSpatialV032Pending = d
    }

    val musicSpatialV032Active: Boolean get() = musicStageV032.isActive
    fun musicSpatialV032Blocks(): Long = musicStageV032.blocksProcessed()
    fun musicSpatialV032PeakOverUnityBlocks(): Long = musicStageV032.peakOverUnityBlockCount()
    fun musicSpatialV032NeutralBlocks(): Long = musicStageV032.neutralBlockCount()
    fun musicSpatialTelemetryV032(): StageTelemetryV032 = musicStageV032.telemetry()
    // Lightweight per-block accessors (no allocation) for benches and diagnostics.
    fun musicSpatialV030LastOutPeak(): Float = musicStageV030.lastOutPeak()
    fun musicSpatialV031LastOutPeak(): Float = musicStageV031.lastOutPeak()
    fun musicSpatialV032LastPreLimiterPeak(): Float = musicStageV032.lastPreLimiterPeak()
    fun musicSpatialV032LastWetGuardDb(): Float = musicStageV032.lastWetGuardDb()
    fun musicSpatialV032LastBassGuardGain(): Float = musicStageV032.lastBassGuardGain()

    fun setMusicSpatialV031(d: SpatialDirectiveV031?) {
        musicSpatialV031Pending = d
    }

    val musicSpatialV031Active: Boolean get() = musicStageV031.isActive
    fun musicSpatialV031Blocks(): Long = musicStageV031.blocksProcessed()
    fun musicSpatialV031PeakOverUnityBlocks(): Long = musicStageV031.peakOverUnityBlockCount()
    fun musicSpatialV031NeutralBlocks(): Long = musicStageV031.neutralBlockCount()
    fun musicSpatialTelemetryV031(): StageTelemetryV031 = musicStageV031.telemetry()

    fun setMusicSpatialV030(d: SpatialDirectiveV030?) {
        musicSpatialV030Pending = d
    }

    val musicSpatialV030Active: Boolean get() = musicStageV030.isActive
    fun musicSpatialV030Blocks(): Long = musicStageV030.blocksProcessed()
    fun musicSpatialV030PeakOverUnityBlocks(): Long = musicStageV030.peakOverUnityBlockCount()
    fun musicSpatialV030NeutralBlocks(): Long = musicStageV030.neutralBlockCount()

    /** Control thread: snapshot of the v0.30 music stage telemetry (copies the sample snapshot). */
    fun musicSpatialTelemetryV030(): StageTelemetryV030 = musicStageV030.telemetry()

    companion object {
        // v0.15: spatial slots are keyed by (type, occurrence) instead of list position. Each
        // of the 5 spatial types owns SPATIAL_SLOTS_PER_TYPE slots so multilayer modes (4 x 16D)
        // keep their independent units, while a layer change can no longer hand one type's
        // smoothed mix to another type: the old type keeps fading out in its own unit.
        const val SPATIAL_SLOTS_PER_TYPE = 4
        const val MAX_SPATIAL = 5 * SPATIAL_SLOTS_PER_TYPE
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
    // v0.17: independent Artistic Atmosphere bus (synthesised textures mixed on top of music).
    private val atmosphereMixer = AtmosphereMixer(sampleRate)
    private val zeroAtmo = FloatArray(AtmosphereLibrary.SIZE)
    @Volatile private var atmoPending: AtmosphereUpdate? = null
    // v0.18: one-shot atmosphere event request and smooth music ducking (no allocation in render).
    private val atmoEventPending = AtomicReference<AtmosphereEventRequest?>(null)
    // v0.21: spherical propagation bloom request (separate from the 10 atmospheric events).
    private val atmoSpherePending = AtomicReference<AtmosphereSphereRequest?>(null)
    // v0.23: Cinematic stage bus (one-shot cues rendered through SpatialUnit + ReverbUnit).
    // v0.24: both stage buses are kept so the v0.23 A/B bench can replay the historical engine bit for bit.
    private val stageOld = SpatialStageV023(sampleRate, maxFrames)
    private val stageNew = SpatialStageV024(sampleRate, maxFrames)
    @Volatile private var legacyStageV023 = false
    private val stage: StageBus get() = if (legacyStageV023) stageOld else stageNew
    private val stagePending = AtomicReference<StageUpdate?>(null)
    private class StageCueRequest(val sound: Int, val movement: Int, val gain: Float, val phase: Float, val seed: Int, val spatialGain: Float)
    private val stageCueRing = arrayOfNulls<StageCueRequest>(32)
    private val stageCueWrite = java.util.concurrent.atomic.AtomicLong(0L)
    private val stageCueRead = java.util.concurrent.atomic.AtomicLong(0L)
    private val stageL = FloatArray(maxFrames)
    private val stageR = FloatArray(maxFrames)
    private var stageDuck = 1f
    private var stageLevelGain = 1f
    // v0.24 mixing state (music peak envelope and stage peak really injected before the limiter).
    private var stageMusicPeakEnv = 0f
    private var stageAppliedPeak = 0f
    // Solo listening of the stage bus: the music is still analysed for the level reference, then muted in the output.
    @Volatile private var stageSolo = false
    private var atmoDuck = 1f
    /** v0.20 slow gain keeping the bed below the music (music-priority headroom), naive 1.0. */
    private var atmoLevelGain = 1f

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

    // --- v0.14 continuous plan adaptation (audio thread only) ---
    // Wet mixes and tone gains are smoothed instead of jumping when a layer is added or removed.
    // Previous plans are kept while their wet amount decays to zero so a disappearing layer fades
    // out with its state intact (no click, no silence, no limiter reset).
    private var blockWetK = 0.01f
    private val spatialMixSmooth = FloatArray(MAX_SPATIAL)
    private val spatialMixStart = FloatArray(MAX_SPATIAL)
    private val spatialPrev = arrayOfNulls<SpatialPlan>(MAX_SPATIAL)
    private var immersiveMixSmooth = 0f
    private var immersivePrev: ImmersivePlan? = null
    private var ambisonicsMixSmooth = 0f
    private var ambisonicsPrev: AmbisonicsPlan? = null
    private var reverbMixSmooth = 0f
    private var reverbPrev: ReverbPlan? = null
    private var haasMixSmooth = 0f
    private var haasPrev: HaasPlan? = null
    private var widenerMixSmooth = 0f
    private var widenerPrev: WidenerPlan? = null
    private var crossfeedMixSmooth = 0f
    private var crossfeedPrev: CrossfeedPlan? = null
    private var bassMixSmooth = 0f
    private var bassPrevBoost = 0f
    private var bassPrevHarm = 0f
    private var bassPrevActive = false
    private val toneGainSmooth = FloatArray(8)
    private val toneGainApplied = FloatArray(8) { Float.NaN }
    // v0.15: parameter smoothing for layers whose parameters can change while they stay active
    // (SMART adapting width/air/delay/room/boost). NaN = not initialised yet.
    private var immersiveWidthSmooth = Float.NaN
    private var immersiveAirSmooth = Float.NaN
    private var immersiveReflSmooth = Float.NaN
    private var reverbRoomSmooth = Float.NaN
    private var reverbDampSmooth = Float.NaN
    private var reverbWidthSmooth = Float.NaN
    private var reverbPreDelaySmooth = Float.NaN
    private var haasDelaySmooth = Float.NaN
    private var widenerWidthSmooth = Float.NaN
    private var widenerBassMonoSmooth = Float.NaN
    private var crossfeedLevelSmooth = Float.NaN
    private var bassBoostSmooth = Float.NaN
    private var bassHarmSmooth = Float.NaN

    private fun approach(current: Float, target: Float): Float {
        val t = if (target.isFinite()) target else 0f
        if (current == t) return t
        val next = current + (t - current) * blockWetK
        return if (abs(t - next) < 1e-4f) t else next
    }

    /** Same as [approach] but snaps to the first target instead of sweeping from an initial 0. */
    private fun approachInit(current: Float, target: Float): Float =
        if (current.isNaN()) target else approach(current, target)

    /** First slot of the group owned by a spatial effect type (v0.15). */
    private fun spatialSlotGroupFor(t: EffectType): Int = when (t) {
        EffectType.SPATIAL_3D -> 0
        EffectType.BINAURAL -> 1
        EffectType.ORBIT_4D -> 2
        EffectType.ORBIT_8D -> 3
        EffectType.LAYER_16D -> 4
        else -> -1
    }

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
     * v0.17: hands the independent atmosphere bus its target levels (control thread).
     * v0.18: [bedCap] is the style's hard peak ceiling in FS (0 = default 0.35 FS).
     */
    fun setAtmosphere(enabled: Boolean, levels: FloatArray?, bedCap: Float = 0f, style: AtmosphereStyle? = null) {
        atmoPending = AtmosphereUpdate(enabled, levels?.copyOf(), bedCap, style)
    }

    /**
     * v0.19: requests one short atmospheric event on the audio thread. [kind] is an
     * [com.sonicsphere.core.atmosphere.AtmosphereEventKind] ordinal, or -1 for the style cycle.
     */
    fun triggerAtmosphereEvent(kind: Int = -1, gain: Float = 1f) {
        atmoEventPending.set(AtmosphereEventRequest(kind, if (gain.isFinite()) gain.coerceIn(0.25f, 1.25f) else 1f))
    }

    /**
     * v0.21: requests one spherical propagation bloom on the audio thread. [kind] is a
     * [com.sonicsphere.core.atmosphere.SpatialBloomKind] ordinal.
     */
    fun triggerAtmosphereSphere(kind: Int = 0, gain: Float = 1f) {
        atmoSpherePending.set(AtmosphereSphereRequest(kind, if (gain.isFinite()) gain.coerceIn(0.25f, 1.25f) else 1f))
    }

    /**
     * v0.23: enables/disables the Cinematic stage bus and sets its style (control thread).
     * Disabling is immediate: the next block is exact digital silence on this bus.
     */
    fun setStage(enabled: Boolean, style: AtmosphereStyle? = null) {
        stagePending.set(StageUpdate(enabled, style))
    }

    /**
     * v0.23: solos the Cinematic stage bus (listening / A-B bench). The music keeps feeding the
     * level reference and the AGC of the bus, but is muted in the output, so the soloed bus has
     * exactly the level it has in the real mix (never boosted).
     */
    fun setStageSolo(on: Boolean) {
        stageSolo = on
    }

    /**
     * v0.23: queues one shot on the Cinematic stage bus (control thread, lock-free SPSC ring).
     * The audio thread drains the ring at the next block boundary and renders the cue through
     * the existing SpatialUnit panner + the single shared ReverbUnit.
     */
    fun triggerStageCue(soundOrdinal: Int, movementOrdinal: Int, gain: Float, phase: Float, seed: Int, spatialGain: Float = 1f) {
        val w = stageCueWrite.get()
        val r = stageCueRead.get()
        if (w - r >= stageCueRing.size) return
        val g = if (gain.isFinite()) gain.coerceIn(0.2f, 1.25f) else 1f
        val p = if (phase.isFinite()) phase else 0f
        val sg = if (spatialGain.isFinite()) spatialGain.coerceIn(0f, 1f) else 1f
        stageCueRing[(w and (stageCueRing.size - 1).toLong()).toInt()] = StageCueRequest(soundOrdinal, movementOrdinal, g, p, seed, sg)
        stageCueWrite.lazySet(w + 1)
    }

    /**
     * v0.24: selects the stage engine. false (default) = [SpatialStageV024]; true = the historical
     * [SpatialStageV023] engine, kept only for the reproducibility bench of the v0.23 measures.
     * Call on the control thread while the stage is disabled.
     */
    fun setLegacyStageV023(legacy: Boolean) {
        if (legacyStageV023 == legacy) return
        stageOld.setEnabled(false); stageNew.setEnabled(false)
        legacyStageV023 = legacy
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
        atmosphereMixer.setEnabled(false)
        atmosphereMixer.reset()
        atmosphereMixer.clearSourceCharacter()
        atmoEventPending.set(null)
        atmoSpherePending.set(null)
        atmoDuck = 1f
        atmoLevelGain = 1f
        stageOld.setEnabled(false); stageOld.reset()
        stageNew.setEnabled(false); stageNew.reset()
        stagePending.set(null)
        musicSpatialPending = null
        musicStage.reset()
        musicSpatialV026Pending = null
        musicStageV026.reset()
        musicSpatialV027Pending = null
        musicStageV027.reset()
        musicSpatialV028Pending = null
        musicStageV028.reset()
        musicSpatialV029Pending = null
        musicStageV029.reset()
        musicSpatialV030Pending = null
        musicStageV030.reset()
        musicSpatialV031Pending = null
        musicStageV031.reset()
        musicSpatialV032Pending = null
        musicStageV032.reset()
        musicSpatialV033Pending = null
        musicStageV033.reset()
        musicSpatialV034Pending = null
        musicStageV034.reset()
        lookaheadBuffer.requestProfile(LookaheadProfileV034.OFF)
        lookaheadBuffer.requestFlush()
        lookaheadResetRequested = true
        musicSpatialV035Pending = null
        musicSpatialV036Pending = null
        musicStageV036.reset()
        musicSpatialV037Pending = null
        musicStageV037.reset()
        musicSpatialV038Pending = null
        musicStageV038.reset()
        musicSpatialV039Pending = null
        musicStageV039.reset()
        musicSpatialV040Pending = null
        musicStageV040.reset()
        musicSpatialV041Pending = null
        musicStageV041.reset()
        musicSpatialV042Pending = null
        musicStageV042.reset()
        musicStageV035.reset()
        lookaheadBufferV35.requestProfile(LookaheadProfileV035.OFF)
        lookaheadBufferV35.requestFlush()
        lookaheadResetRequestedV35 = true
        lookaheadUseV35 = false
        stageCueRead.set(stageCueWrite.get())
        stageDuck = 1f
        stageLevelGain = 1f
        stageMusicPeakEnv = 0f
        stageAppliedPeak = 0f
        telemetry.stageBlocks = 0L; telemetry.stageLimiterBlocks = 0L
        telemetry.stageBedRms = 0f; telemetry.stageBedPeak = 0f; telemetry.stageMusicPeak = 0f
        telemetry.stageOutPeak = 0f; telemetry.stageDuckDb = 0f; telemetry.stageLimiterGrDb = 0f
        telemetry.stageActiveVoices = 0; telemetry.stageLastBlockNanos = 0L
        telemetry.atmoRenderedMask = 0
        telemetry.atmoBedRms = 0f; telemetry.atmoBedPeak = 0f; telemetry.atmoMusicPeak = 0f
        telemetry.atmoOutPeak = 0f; telemetry.atmoDuckDb = 0f; telemetry.atmoLimiterGrDb = 0f
        telemetry.atmoBlocks = 0L; telemetry.atmoLimiterBlocks = 0L; telemetry.atmoLastBlockNanos = 0L
        queuedPlan = null
        fadeOutActive = false
        swapFade = 1f
        fadeInHold = 0
        hasRendered = false
        timeSec = 0f
        // v0.14 continuous adaptation state.
        for (i in 0 until MAX_SPATIAL) { spatialMixSmooth[i] = 0f; spatialPrev[i] = null }
        immersiveMixSmooth = 0f; immersivePrev = null
        ambisonicsMixSmooth = 0f; ambisonicsPrev = null
        reverbMixSmooth = 0f; reverbPrev = null
        haasMixSmooth = 0f; haasPrev = null
        widenerMixSmooth = 0f; widenerPrev = null
        crossfeedMixSmooth = 0f; crossfeedPrev = null
        bassMixSmooth = 0f; bassPrevBoost = 0f; bassPrevHarm = 0f; bassPrevActive = false
        for (i in 0 until 8) { toneGainSmooth[i] = 0f; toneGainApplied[i] = Float.NaN }
        immersiveWidthSmooth = Float.NaN; immersiveAirSmooth = Float.NaN; immersiveReflSmooth = Float.NaN
        reverbRoomSmooth = Float.NaN; reverbDampSmooth = Float.NaN; reverbWidthSmooth = Float.NaN; reverbPreDelaySmooth = Float.NaN
        haasDelaySmooth = Float.NaN
        widenerWidthSmooth = Float.NaN; widenerBassMonoSmooth = Float.NaN
        crossfeedLevelSmooth = Float.NaN
        bassBoostSmooth = Float.NaN; bassHarmSmooth = Float.NaN
        telemetry.planSwaps = 0L; telemetry.swapFades = 0L; telemetry.limiterResets = 0L; telemetry.maxBlockNanos = 0L
    }

    /**
     * True when moving from [old] to [new] changes the output path itself (bypass or A/B loudness
     * match). v0.14: adding/removing an effect layer no longer triggers a fade to silence and a
     * limiter reset. The signal stays continuous through smoothed wet mixes and preserved effect
     * state, so SMART Immersive adapting its artistic layers never cuts the audio.
     */
    private fun needsSwapFade(old: CompiledPlan, new: CompiledPlan): Boolean =
        old.bypass != new.bypass || old.loudnessMatch != new.loudnessMatch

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
                telemetry.limiterResets++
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
        val spatialTypeCount = IntArray(5)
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
                EffectType.SPATIAL_3D, EffectType.BINAURAL, EffectType.ORBIT_4D, EffectType.ORBIT_8D, EffectType.LAYER_16D -> {
                    val group = spatialSlotGroupFor(l.type)
                    val occurrence = if (group >= 0) spatialTypeCount[group] else SPATIAL_SLOTS_PER_TYPE
                    if (group >= 0 && occurrence < SPATIAL_SLOTS_PER_TYPE) {
                        spatialTypeCount[group] = occurrence + 1
                        val slot = group * SPATIAL_SLOTS_PER_TYPE + occurrence
                        // v0.7.4: SPATIAL_3D is static placement; ORBIT types move; BINAURAL is
                        // ITD/head-shadow. v0.15: the slot is keyed by (type, occurrence), never
                        // by list position.
                        val cand = when (l.type) {
                            EffectType.SPATIAL_3D -> SpatialPlan(
                                slot = slot, type = l.type, mix = m, gain = g, moving = false,
                                speedHz = 0f, radius = l.param("width", 0.6f) * 0.55f, depth = 0f, elevationAmount = l.param("elevation", 0f),
                                baseDistance = l.param("depth", 0.25f), focus = l.param("focus", 0f),
                                stereoKeep = l.param("stereoKeep", l.param("width", 0.6f)), hrtf = l.param("hrtf", 0.45f),
                                phaseRad = 0.5f, wobble = 0f, rhythm = 0f,
                            )
                            EffectType.BINAURAL -> SpatialPlan(
                                slot = slot, type = l.type, mix = m, gain = g, moving = false,
                                speedHz = 0f, radius = 0f, depth = 0f, elevationAmount = l.param("elevation", 0f),
                                baseDistance = l.param("distance", 0.3f), focus = l.param("focus", 0f),
                                stereoKeep = l.param("stereoKeep", l.param("width", 0.7f)), hrtf = l.param("hrtf", 1f),
                                phaseRad = 0f, wobble = 0f, rhythm = 0f,
                            )
                            else -> SpatialPlan(
                                slot = slot, type = l.type, mix = m, gain = g, moving = true,
                                speedHz = l.param("speed", 0.15f), radius = l.param("radius", 0.8f),
                                depth = l.param("depth", 0.35f), elevationAmount = l.param("elevation", 0.25f),
                                baseDistance = l.param("distance", 0.35f), focus = 0f,
                                stereoKeep = l.param("stereoKeep", 0.7f), hrtf = l.param("hrtf", 0.65f),
                                phaseRad = l.param("phase", 0f) * DspMath.TWO_PI, wobble = l.param("wobble", 0.15f),
                                rhythm = l.param("rhythm", 0f),
                            )
                        }
                        spatial += cand
                    }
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
        // Tone gains are smoothed per block in render() (v0.14): no coefficient jump on plan swap.
    }

    /** Applies smoothed tone gains (audio thread): continuous coefficient updates, no click. */
    private fun updateToneSmooth(pl: CompiledPlan) {
        var any = false
        for (i in 0 until 8) {
            val target = if (pl.toneActive) pl.toneGains[i] else 0f
            val g = approach(toneGainSmooth[i], target)
            toneGainSmooth[i] = g
            if (abs(g) < 0.05f) {
                if (toneOn[i]) {
                    toneOn[i] = false
                    toneL[i].setIdentity(); toneR[i].setIdentity()
                    toneGainApplied[i] = 0f
                }
            } else {
                any = true
                if (toneGainApplied[i].isNaN() || abs(toneGainApplied[i] - g) > 0.005f) {
                    val f = min(toneFreqs[i], sampleRate * 0.45f)
                    toneL[i].set(toneTypes[i], sampleRate, f, toneQ[i], g)
                    toneR[i].set(toneTypes[i], sampleRate, f, toneQ[i], g)
                    toneOn[i] = true
                    toneGainApplied[i] = g
                }
            }
        }
        toneAny = any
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
        // v0.34 true lookahead (external sources): fixed-delay ring. OFF = bit-exact passthrough
        // (no copy back); active = play what was captured D samples ago and analyse the captured
        // samples that are still ahead of the output (the only honest "future" of a live source).
        if (lookaheadUseV35) {
            lookaheadBufferV35.pushAndPull(inL, inR, laL, laR, n)
            if (lookaheadResetRequestedV35) {
                lookaheadResetRequestedV35 = false
                futureAnalyzerV35.reset()
            }
            if (lookaheadBufferV35.isEnabled) {
                futureAnalyzerV35.feed(laL, laR, n, lookaheadBufferV35.writtenSamples() - n)
                for (i in 0 until n) { inL[i] = laL[i]; inR[i] = laR[i] }
            }
        } else {
            lookaheadBuffer.pushAndPull(inL, inR, laL, laR, n)
            if (lookaheadResetRequested) {
                lookaheadResetRequested = false
                futureAnalyzer.reset()
            }
            if (lookaheadBuffer.isEnabled) {
                futureAnalyzer.feed(laL, laR, n, lookaheadBuffer.writtenSamples() - n)
                for (i in 0 until n) { inL[i] = laL[i]; inR[i] = laR[i] }
            }
        }
        // Per-block smoothing coefficient (~40 ms time constant), independent of the block size.
        blockWetK = (1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.040f))).coerceIn(0.001f, 1f)

        val pending = pendingPlan
        if (pending != null) {
            pendingPlan = null
            if (fadeOutActive) {
                // Another request arrived during the fade-out: the latest plan wins.
                queuedPlan = pending
            } else if (hasRendered && needsSwapFade(plan, pending)) {
                // Output-path change only (bypass / A/B loudness match): short fade to zero so the
                // path switch cannot click, then the new plan is applied and faded in.
                queuedPlan = pending
                fadeOutActive = true
                telemetry.swapFades++
            } else {
                plan = pending
                applyPlan(pending)
                queuedPlan = null
                telemetry.planSwaps++
            }
        }
        // v0.17: hand-off to the independent atmosphere bus (control thread -> audio thread).
        val atmo = atmoPending
        if (atmo != null) {
            atmoPending = null
            if (atmo.enabled && atmo.levels != null) {
                atmosphereMixer.setStyle(atmo.style)
                atmosphereMixer.setTarget(atmo.levels)
                atmosphereMixer.setBedCap(atmo.bedCap)
                if (!atmosphereMixer.isEnabled) atmosphereMixer.setEnabled(true)
            } else {
                // v0.20: disabling is immediate and reliable (SMART stopped, mode changed or
                // ambience deactivated): the bus is silent from the very next block and can no
                // longer wake up for a stale event. Source character fades smoothly on its own.
                atmosphereMixer.setEnabled(false)
                atmoEventPending.set(null)
                atmoSpherePending.set(null)
                // Keep atmoDuck: when the bus stops, the small duck releases smoothly over
                // ~220 ms on the music (no gain step / click); telemetry reports no duck.
                telemetry.atmoRenderedMask = 0
                telemetry.atmoBedRms = 0f; telemetry.atmoBedPeak = 0f; telemetry.atmoMusicPeak = 0f
                telemetry.atmoOutPeak = 0f; telemetry.atmoDuckDb = 0f; telemetry.atmoLimiterGrDb = 0f
                telemetry.atmoLastBlockNanos = 0L
            }
        }
        val evReq = atmoEventPending.getAndSet(null)
        if (evReq != null) {
            // An event may arrive between two texture targets: wake the bus for the one-shot.
            if (!atmosphereMixer.isEnabled) atmosphereMixer.setEnabled(true)
            atmosphereMixer.triggerEvent(evReq.kind, evReq.gain)
        }
        val sphReq = atmoSpherePending.getAndSet(null)
        if (sphReq != null) {
            // A spherical bloom may arrive between two texture targets: wake the bus for it.
            if (!atmosphereMixer.isEnabled) atmosphereMixer.setEnabled(true)
            atmosphereMixer.triggerSphere(sphReq.kind, sphReq.gain)
        }
        // v0.23: Cinematic stage bus hand-off (control thread -> audio thread).
        val stg = stagePending.getAndSet(null)
        if (stg != null) {
            if (stg.enabled) {
                stage.setStyle(stg.style)
                if (!stage.isEnabled) stage.setEnabled(true)
            } else {
                stage.setEnabled(false)
                stageCueRead.set(stageCueWrite.get())
                telemetry.stageBedRms = 0f; telemetry.stageBedPeak = 0f; telemetry.stageMusicPeak = 0f
                telemetry.stageOutPeak = 0f; telemetry.stageDuckDb = 0f; telemetry.stageLimiterGrDb = 0f
                telemetry.stageActiveVoices = 0; telemetry.stageLastBlockNanos = 0L
            }
        }
        if (stage.isEnabled) {
            var rd = stageCueRead.get()
            val wr = stageCueWrite.get()
            while (rd < wr) {
                val idx = (rd and (stageCueRing.size - 1).toLong()).toInt()
                val req = stageCueRing[idx]
                stageCueRing[idx] = null
                if (req != null) stage.triggerWithSpatial(req.sound, req.movement, req.gain, req.phase, req.seed, req.spatialGain)
                rd++
            }
            stageCueRead.set(rd)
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
            // v0.17: bypass means the original signal, so the atmosphere bus is silenced immediately.
            if (atmosphereMixer.isEnabled) atmosphereMixer.setEnabled(false)
            atmosphereMixer.clearSourceCharacter()
            atmoEventPending.set(null)
            atmoSpherePending.set(null)
            atmoDuck = 1f
            atmoLevelGain = 1f
            silenceStageForBypass()
            telemetry.atmoRenderedMask = 0
            telemetry.atmoBedRms = 0f; telemetry.atmoBedPeak = 0f; telemetry.atmoMusicPeak = 0f
            telemetry.atmoOutPeak = 0f; telemetry.atmoDuckDb = 0f; telemetry.atmoLimiterGrDb = 0f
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
        // Bass: smoothed presence (v0.14) so layer add/remove never clicks.
        val bassStart = bassMixSmooth
        bassMixSmooth = approach(bassMixSmooth, if (pl.bassActive) 1f else 0f)
        if (pl.bassActive) { bassPrevActive = true; bassPrevBoost = pl.bassBoostDb; bassPrevHarm = pl.bassHarmonics }
        if (pl.bassActive || (bassPrevActive && (bassMixSmooth > 0.001f || bassStart > 0.001f))) {
            val tBoost = if (pl.bassActive) pl.bassBoostDb else bassPrevBoost
            val tHarm = if (pl.bassActive) pl.bassHarmonics else bassPrevHarm
            bassBoostSmooth = approachInit(bassBoostSmooth, tBoost)
            bassHarmSmooth = approachInit(bassHarmSmooth, tHarm)
            bass.boostDb = bassBoostSmooth
            bass.harmonics = bassHarmSmooth
            if (bassStart >= 0.999f && bassMixSmooth >= 0.999f) {
                bass.process(workL, workR, n)
            } else {
                System.arraycopy(workL, 0, tmpL, 0, n); System.arraycopy(workR, 0, tmpR, 0, n)
                bass.process(workL, workR, n)
                blendWetRamp(workL, workR, tmpL, tmpR, n, bassStart, bassMixSmooth, 1f)
            }
        } else if (!pl.bassActive) {
            bassPrevActive = false
        }
        if (pl.eqActive) eq.process(workL, workR, n)
        updateToneSmooth(pl)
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
        renderSpatialLayers(pl, n, workL, workR)

        // 2b. v0.25 music spatial stage ----------------------------------------
        // SMART identity processing applied to the music signal itself (no added sound). It runs
        // after the user's spatial layers and before the space/stereo/dynamics stages. Inactive
        // or neutral directive = bit-exact passthrough; bypass never touches it.
        if (!pl.bypass) {
            val d42 = musicSpatialV042Pending
            val d41 = musicSpatialV041Pending
            val d40 = musicSpatialV040Pending
            val d39 = musicSpatialV039Pending
            val d38 = musicSpatialV038Pending
            val d37 = musicSpatialV037Pending
            val d36 = musicSpatialV036Pending
            val d35 = musicSpatialV035Pending
            val d34 = musicSpatialV034Pending
            val d33 = musicSpatialV033Pending
            val d32 = musicSpatialV032Pending
            val d31 = musicSpatialV031Pending
            val d30 = musicSpatialV030Pending
            val d29 = musicSpatialV029Pending
            val d28 = musicSpatialV028Pending
            val d27 = musicSpatialV027Pending
            val d26 = musicSpatialV026Pending
            if (d42 != null) musicStageV042.process(workL, workR, n, d42)
            else if (d41 != null) musicStageV041.process(workL, workR, n, d41)
            else if (d40 != null) musicStageV040.process(workL, workR, n, d40)
            else if (d39 != null) musicStageV039.process(workL, workR, n, d39)
            else if (d38 != null) musicStageV038.process(workL, workR, n, d38)
            else if (d37 != null) musicStageV037.process(workL, workR, n, d37)
            else if (d36 != null) musicStageV036.process(workL, workR, n, d36)
            else if (d35 != null) musicStageV035.process(workL, workR, n, d35)
            else if (d34 != null) musicStageV034.process(workL, workR, n, d34)
            else if (d33 != null) musicStageV033.process(workL, workR, n, d33)
            else if (d32 != null) musicStageV032.process(workL, workR, n, d32)
            else if (d31 != null) musicStageV031.process(workL, workR, n, d31)
            else if (d30 != null) musicStageV030.process(workL, workR, n, d30)
            else if (d29 != null) musicStageV029.process(workL, workR, n, d29)
            else if (d28 != null) musicStageV028.process(workL, workR, n, d28)
            else if (d27 != null) musicStageV027.process(workL, workR, n, d27)
            else if (d26 != null) musicStageV026.process(workL, workR, n, d26)
            else musicStage.process(workL, workR, n, musicSpatialPending)
        }

        // 3. Space stage ------------------------------------------------------
        val reverbStart = reverbMixSmooth
        reverbMixSmooth = approach(reverbMixSmooth, pl.reverb?.mix ?: 0f)
        val reverbNew = pl.reverb
        if (reverbNew != null) {
            if (reverbPrev == null && reverbStart <= 0.001f) {
                reverbRoomSmooth = reverbNew.room; reverbDampSmooth = reverbNew.damping
                reverbWidthSmooth = reverbNew.width; reverbPreDelaySmooth = reverbNew.preDelayMs
            } else {
                reverbRoomSmooth = approachInit(reverbRoomSmooth, reverbNew.room)
                reverbDampSmooth = approachInit(reverbDampSmooth, reverbNew.damping)
                reverbWidthSmooth = approachInit(reverbWidthSmooth, reverbNew.width)
                reverbPreDelaySmooth = approachInit(reverbPreDelaySmooth, reverbNew.preDelayMs)
            }
            reverbPrev = reverbNew
        } else if (reverbMixSmooth <= 0.001f) reverbPrev = null
        reverbPrev?.let { rv ->
            val w0 = reverbStart; val w1 = reverbMixSmooth
            if (w0 > 0.001f || w1 > 0.001f) {
                reverb.roomSize = if (reverbRoomSmooth.isNaN()) rv.room else reverbRoomSmooth
                reverb.damping = if (reverbDampSmooth.isNaN()) rv.damping else reverbDampSmooth
                reverb.width = if (reverbWidthSmooth.isNaN()) rv.width else reverbWidthSmooth
                reverb.preDelayMs = if (reverbPreDelaySmooth.isNaN()) rv.preDelayMs else reverbPreDelaySmooth
                reverb.processWet(workL, workR, wetL, wetR, n)
                val invN = 1f / n
                for (i in 0 until n) {
                    val g = (w0 + (w1 - w0) * (i * invN)) * rv.gain
                    workL[i] += wetL[i] * g
                    workR[i] += wetR[i] * g
                }
            }
        }
        haasMixSmooth = approach(haasMixSmooth, pl.haas?.send ?: 0f)
        val haasNew = pl.haas
        if (haasNew != null) {
            if (haasPrev == null && haasMixSmooth <= 0.001f) haasDelaySmooth = haasNew.delayMs
            else haasDelaySmooth = approachInit(haasDelaySmooth, haasNew.delayMs)
            haasPrev = haasNew
        } else if (haasMixSmooth <= 0.001f) haasPrev = null
        haasPrev?.let { h ->
            if (haasMixSmooth > 0.001f) {
                haas.delayMs = if (haasDelaySmooth.isNaN()) h.delayMs else haasDelaySmooth
                haas.mix = haasMixSmooth
                haas.process(workL, workR, n)
            }
        }

        // 4. Stereo stage -----------------------------------------------------
        val widenerStart = widenerMixSmooth
        widenerMixSmooth = approach(widenerMixSmooth, pl.widener?.mix ?: 0f)
        val widenerNew = pl.widener
        if (widenerNew != null) {
            if (widenerPrev == null && widenerStart <= 0.001f) {
                widenerWidthSmooth = widenerNew.width; widenerBassMonoSmooth = widenerNew.bassMonoHz
            } else {
                widenerWidthSmooth = approachInit(widenerWidthSmooth, widenerNew.width)
                widenerBassMonoSmooth = approachInit(widenerBassMonoSmooth, widenerNew.bassMonoHz)
            }
            widenerPrev = widenerNew
        } else if (widenerMixSmooth <= 0.001f) widenerPrev = null
        widenerPrev?.let { w ->
            val w0 = widenerStart; val w1 = widenerMixSmooth
            if (w0 > 0.001f || w1 > 0.001f) {
                System.arraycopy(workL, 0, tmpL, 0, n)
                System.arraycopy(workR, 0, tmpR, 0, n)
                widener.width = if (widenerWidthSmooth.isNaN()) w.width else widenerWidthSmooth
                widener.bassMonoHz = if (widenerBassMonoSmooth.isNaN()) w.bassMonoHz else widenerBassMonoSmooth
                widener.protectMono = w.protectMono
                widener.process(workL, workR, n, sampleRate)
                blendWetRamp(workL, workR, tmpL, tmpR, n, w0, w1, w.gain)
            }
        }
        val crossfeedStart = crossfeedMixSmooth
        crossfeedMixSmooth = approach(crossfeedMixSmooth, pl.crossfeed?.mix ?: 0f)
        val crossfeedNew = pl.crossfeed
        if (crossfeedNew != null) {
            if (crossfeedPrev == null && crossfeedStart <= 0.001f) crossfeedLevelSmooth = crossfeedNew.level
            else crossfeedLevelSmooth = approachInit(crossfeedLevelSmooth, crossfeedNew.level)
            crossfeedPrev = crossfeedNew
        } else if (crossfeedMixSmooth <= 0.001f) crossfeedPrev = null
        crossfeedPrev?.let { c ->
            val w0 = crossfeedStart; val w1 = crossfeedMixSmooth
            if (w0 > 0.001f || w1 > 0.001f) {
                System.arraycopy(workL, 0, tmpL, 0, n)
                System.arraycopy(workR, 0, tmpR, 0, n)
                crossfeed.level = if (crossfeedLevelSmooth.isNaN()) c.level else crossfeedLevelSmooth
                crossfeed.process(workL, workR, n)
                blendWetRamp(workL, workR, tmpL, tmpR, n, w0, w1, c.gain)
            }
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
        var atmoActiveForLimiter = false
        if (!outputStageActive) {
            // Historical path: effects -> master gain -> atmosphere -> limiter -> bypass crossfade.
            if (!pl.bypass) {
                val a1 = mixAtmosphereBeforeLimiter(workL, workR, n)
                val a2 = mixStageBeforeLimiter(workL, workR, n)
                atmoActiveForLimiter = a1 || a2
            } else {
                silenceAtmosphereForBypass()
                silenceStageForBypass()
            }
            limiter.predictiveAttack = musicSpatialV030Pending != null || musicSpatialV031Pending != null || musicSpatialV032Pending != null || musicSpatialV033Pending != null || musicSpatialV034Pending != null || musicSpatialV035Pending != null || musicSpatialV036Pending != null || musicSpatialV037Pending != null || musicSpatialV038Pending != null || musicSpatialV039Pending != null || musicSpatialV040Pending != null || musicSpatialV041Pending != null || musicSpatialV042Pending != null
            limiter.process(workL, workR, n, sampleRate)
            limGr = limiter.meterMaxGrDb
            limiter.resetMeter()
            if (atmoActiveForLimiter) recordAtmosphereAfterLimiter(workL, workR, n, limGr)
            recordStageAfterLimiter(n, limGr)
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
            // v0.20: atmosphere is mixed BEFORE the safety limiter, never after it.
            // v0.23: the Cinematic stage bus is mixed at the same point (music-priority headroom).
            if (!pl.bypass) {
                val a1 = mixAtmosphereBeforeLimiter(outL, outR, n)
                val a2 = mixStageBeforeLimiter(outL, outR, n)
                atmoActiveForLimiter = a1 || a2
            } else {
                silenceAtmosphereForBypass()
                silenceStageForBypass()
            }
            // 9. Mandatory safety limiter on the final signal (normalisation + volume included).
            limiter.predictiveAttack = musicSpatialV030Pending != null || musicSpatialV031Pending != null || musicSpatialV032Pending != null || musicSpatialV033Pending != null || musicSpatialV034Pending != null || musicSpatialV035Pending != null || musicSpatialV036Pending != null || musicSpatialV037Pending != null || musicSpatialV038Pending != null || musicSpatialV039Pending != null || musicSpatialV040Pending != null || musicSpatialV041Pending != null || musicSpatialV042Pending != null
            limiter.process(outL, outR, n, sampleRate)
            limGr = limiter.meterMaxGrDb
            limiter.resetMeter()
            if (atmoActiveForLimiter) recordAtmosphereAfterLimiter(outL, outR, n, limGr)
            recordStageAfterLimiter(n, limGr)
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

    /**
     * v0.20: mixes the atmosphere bus into the music buffers BEFORE the safety limiter. The
     * music stays priority: the optional duck is bounded (< 1.5 dB) and smoothed, the bed is
     * bounded by its style ceiling; no post-limiter addition and no hard sample clamp remain.
     * @return true when the bus was active and was mixed.
     */

    /**
     * v0.39 CPU: spatial-layer parallel blend extracted from [render] (identical arithmetic).
     * Keeping it out of render() brings EngineCore.render below HotSpot's 8000-byte
     * DontCompileHugeMethods limit (V0.38: 9133 bytes, so the hot render loop was not JIT-compiled).
     */
    private fun renderSpatialLayers(pl: CompiledPlan, n: Int, workL: FloatArray, workR: FloatArray) {
        // v0.14: wet mixes are smoothed and the previous plan is kept while it fades out. A layer
        // that SMART adds or removes therefore fades in/out continuously without touching the
        // limiter or the rest of the graph.
        for (s in 0 until MAX_SPATIAL) {
            spatialMixStart[s] = spatialMixSmooth[s]
            // v0.15: each slot belongs to one spatial type, so a plan change can never hand an
            // old type's smoothed mix to a different type. Lookup is allocation-free.
            var cur: SpatialPlan? = null
            for (k in 0 until pl.spatial.size) {
                val c = pl.spatial[k]
                if (c.slot == s) { cur = c; break }
            }
            if (cur != null) spatialPrev[s] = cur
            spatialMixSmooth[s] = approach(spatialMixSmooth[s], cur?.mix ?: 0f)
            if (cur == null && spatialMixSmooth[s] <= 0.001f) spatialPrev[s] = null
        }
        val immersiveStart = immersiveMixSmooth
        immersiveMixSmooth = approach(immersiveMixSmooth, pl.immersive?.mix ?: 0f)
        val immersiveNew = pl.immersive
        if (immersiveNew != null) {
            if (immersivePrev == null && immersiveStart <= 0.001f) {
                immersiveWidthSmooth = immersiveNew.width
                immersiveAirSmooth = immersiveNew.air
                immersiveReflSmooth = immersiveNew.reflections
            } else {
                immersiveWidthSmooth = approachInit(immersiveWidthSmooth, immersiveNew.width)
                immersiveAirSmooth = approachInit(immersiveAirSmooth, immersiveNew.air)
                immersiveReflSmooth = approachInit(immersiveReflSmooth, immersiveNew.reflections)
            }
            immersivePrev = immersiveNew
        } else if (immersiveMixSmooth <= 0.001f) immersivePrev = null
        val ambisonicsStart = ambisonicsMixSmooth
        ambisonicsMixSmooth = approach(ambisonicsMixSmooth, pl.ambisonics?.mix ?: 0f)
        if (pl.ambisonics != null) ambisonicsPrev = pl.ambisonics
        else if (ambisonicsMixSmooth <= 0.001f) ambisonicsPrev = null

        var anySpatial = false
        for (s in 0 until MAX_SPATIAL) {
            if (spatialPrev[s] != null && (spatialMixSmooth[s] > 0.001f || spatialMixStart[s] > 0.001f)) anySpatial = true
        }
        val hasImmersive = immersivePrev != null && (immersiveMixSmooth > 0.001f || immersiveStart > 0.001f)
        val hasAmbisonics = ambisonicsPrev != null && (ambisonicsMixSmooth > 0.001f || ambisonicsStart > 0.001f)
        if (anySpatial || hasImmersive || hasAmbisonics) {
            System.arraycopy(workL, 0, spInL, 0, n)
            System.arraycopy(workR, 0, spInR, 0, n)
            Arrays.fill(accL, 0, n, 0f)
            Arrays.fill(accR, 0, n, 0f)
            var sumStart = 0f
            var sumEnd = 0f
            val invN = 1f / n
            var visIdx = 0

            for (s in 0 until MAX_SPATIAL) {
                val sp = spatialPrev[s] ?: continue
                val w0 = spatialMixStart[s]
                val w1 = spatialMixSmooth[s]
                if (w0 <= 0.001f && w1 <= 0.001f) continue
                sumStart += w0; sumEnd += w1
                val unit = spatialUnits[s]
                var off = 0
                while (off < n) {
                    val bn = min(SUB_BLOCK, n - off)
                    computePose(sp, timeSec + off.toFloat() / sampleRate, poseScratch)
                    unit.process(spInL, spInR, unitL, unitR, off, bn, poseScratch[0], poseScratch[1], poseScratch[2], sp.stereoKeep, sp.hrtf)
                    off += bn
                }
                for (i in 0 until n) {
                    val w = (w0 + (w1 - w0) * (i * invN)) * sp.gain
                    accL[i] += unitL[i] * w
                    accR[i] += unitR[i] * w
                }
                if (visIdx < MAX_VIS) {
                    val v = vis[visIdx++]
                    computePose(sp, timeSec + n.toFloat() / sampleRate, poseScratch)
                    v.type = sp.type; v.mix = w1; v.azimuthRad = poseScratch[0]; v.elevation = poseScratch[1]; v.distance = poseScratch[2]
                }
            }

            if (hasImmersive) {
                val im = immersivePrev!!
                val w0 = immersiveStart
                val w1 = immersiveMixSmooth
                sumStart += w0; sumEnd += w1
                System.arraycopy(spInL, 0, unitL, 0, n)
                System.arraycopy(spInR, 0, unitR, 0, n)
                immersive.width = if (immersiveWidthSmooth.isNaN()) im.width else immersiveWidthSmooth
                immersive.air = if (immersiveAirSmooth.isNaN()) im.air else immersiveAirSmooth
                immersive.reflections = if (immersiveReflSmooth.isNaN()) im.reflections else immersiveReflSmooth
                immersive.process(unitL, unitR, n)
                for (i in 0 until n) {
                    val w = (w0 + (w1 - w0) * (i * invN)) * im.gain
                    accL[i] += unitL[i] * w
                    accR[i] += unitR[i] * w
                }
                if (visIdx < MAX_VIS) {
                    val v = vis[visIdx++]
                    v.type = EffectType.IMMERSIVE; v.mix = w1; v.azimuthRad = 0f; v.elevation = 0.2f; v.distance = 0.15f
                }
            }

            if (hasAmbisonics) {
                val am = ambisonicsPrev!!
                val w0 = ambisonicsStart
                val w1 = ambisonicsMixSmooth
                sumStart += w0; sumEnd += w1
                var off = 0
                while (off < n) {
                    val bn = min(SUB_BLOCK, n - off)
                    val rot = DspMath.TWO_PI * am.rotationSpeed * (timeSec + off.toFloat() / sampleRate) + headYawRad
                    ambisonics.process(spInL, spInR, unitL, unitR, off, bn, rot, am.speakerAngle, am.binaural)
                    off += bn
                }
                for (i in 0 until n) {
                    val w = (w0 + (w1 - w0) * (i * invN)) * am.gain
                    accL[i] += unitL[i] * w
                    accR[i] += unitR[i] * w
                }
                if (visIdx < MAX_VIS) {
                    val v = vis[visIdx++]
                    v.type = EffectType.AMBISONICS; v.mix = w1
                    v.azimuthRad = DspMath.TWO_PI * am.rotationSpeed * (timeSec + n.toFloat() / sampleRate) + headYawRad
                    v.elevation = 0f; v.distance = 0.25f
                }
            }
            visCount = visIdx

            for (i in 0 until n) {
                val sm = sumStart + (sumEnd - sumStart) * (i * invN)
                val dryRemain = max(0f, 1f - sm)
                var l = spInL[i] * dryRemain + accL[i]
                var r = spInR[i] * dryRemain + accR[i]
                if (!DspMath.isFinite(l)) l = 0f
                if (!DspMath.isFinite(r)) r = 0f
                workL[i] = l; workR[i] = r
            }
        } else if (visCount != 0) {
            visCount = 0
        }
    }

    private fun mixAtmosphereBeforeLimiter(musicL: FloatArray, musicR: FloatArray, n: Int): Boolean {
        atmosphereMixer.applySourceCharacter(musicL, musicR, n)
        if (!atmosphereMixer.isEnabled) {
            // Smooth release of the bounded music duck after disabling (<= 1.5 dB).
            if (atmoDuck < 0.9999f) {
                val coeff = 1f - kotlin.math.exp(-1f / (sampleRate * 0.220f))
                for (i in 0 until n) {
                    atmoDuck += (1f - atmoDuck) * coeff
                    musicL[i] *= atmoDuck; musicR[i] *= atmoDuck
                }
                if (atmoDuck > 0.9999f) atmoDuck = 1f
            }
            return false
        }
        var musicPeak = 0f
        var musicSq = 0.0
        for (i in 0 until n) {
            val a = kotlin.math.abs(musicL[i]); if (a > musicPeak) musicPeak = a
            val b = kotlin.math.abs(musicR[i]); if (b > musicPeak) musicPeak = b
            musicSq += (musicL[i].toDouble() * musicL[i] + musicR[i].toDouble() * musicR[i]) * 0.5
        }
        atmosphereMixer.renderWithSource(wetL, wetR, n, musicL, musicR)
        var bedPeak = 0f
        for (i in 0 until n) {
            val a = kotlin.math.abs(wetL[i]); if (a > bedPeak) bedPeak = a
            val b = kotlin.math.abs(wetR[i]); if (b > bedPeak) bedPeak = b
        }
        // Styles carry their own bounded duck (0.8 / 1.2 / 1.5 dB). Legacy callers that only pass
        // a bed ceiling (no style) get the generic bounded 1.2 dB duck so the music makes room
        // before any headroom scaling of the bed.
        val styleDuckDb = atmosphereMixer.maxMusicDuckDb()
        val maxDuckDb = if (styleDuckDb > 0f) styleDuckDb else 1.2f
        val minDuck = 10f.pow(-maxDuckDb / 20f)
        val duckLimit = 0.97f * 0.985f
        val bedWanted = atmosphereMixer.hasActiveTarget() || atmosphereMixer.activeSphereKind() >= 0
        // v0.20 music-priority gain staging: the bed is a fixed-level layer, so on a quiet
        // passage it would otherwise equal or exceed the music. A slow (250 ms) gain keeps the
        // bed RMS under a style-specific fraction of the music RMS, which preserves the music
        // as the priority, limits coloration/loudness jump and stays smooth (no pumping).
        val bedRmsRaw = atmosphereMixer.lastBlockRms()
        val musicRms = kotlin.math.sqrt(musicSq / n)
        val relCeiling = when (atmosphereMixer.style()) {
            AtmosphereStyle.DIRECTOR -> 0.35f
            AtmosphereStyle.CINEMATIC -> 0.45f
            AtmosphereStyle.DREAMSCAPE -> 0.50f
            // Legacy callers that only pass a bed ceiling keep the style hierarchy.
            null -> (0.23f + atmosphereMixer.bedCap()).coerceIn(0.30f, 0.55f)
        }
        var levelTarget = 1f
        if (bedWanted && bedRmsRaw > 1e-5f && musicRms > 2e-4) {
            val maxBed = (musicRms * relCeiling).toFloat()
            if (bedRmsRaw > maxBed) levelTarget = (maxBed / bedRmsRaw).coerceIn(0.04f, 1f)
        }
        val levelCoeff = 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.25f))
        atmoLevelGain += (levelTarget - atmoLevelGain) * levelCoeff
        if (kotlin.math.abs(levelTarget - atmoLevelGain) < 1e-4f) atmoLevelGain = levelTarget
        val levelGain = atmoLevelGain
        val bedPeakL = bedPeak * levelGain
        val need = if (bedWanted && bedPeakL > 1e-5f && musicPeak > 1e-5f && musicPeak + bedPeakL > duckLimit && musicPeak < 0.97f)
            ((duckLimit - bedPeakL) / musicPeak).coerceIn(minDuck, 1f) else 1f
        // Fast attack (~12 ms), slow release (~220 ms): bounded, no pumping.
        val duckCoeff = if (need < atmoDuck) 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.012f))
            else 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.220f))
        atmoDuck += (need - atmoDuck) * duckCoeff
        val duck = atmoDuck
        // v0.20 headroom management: the music stays priority. After the bounded duck, if the
        // bed would still push the sum over the pre-limiter headroom target (e.g. a dense, hot
        // master), the BED is scaled down for this block instead of leaning permanently on the
        // safety limiter. No extra music duck, no hard clamp, no blind gain increase.
        val musicAfter = musicPeak * duck
        val peakGain = if (bedWanted && bedPeakL > 1e-5f) {
            if (musicAfter >= duckLimit) 0f
            else if (musicAfter + bedPeakL > duckLimit) ((duckLimit - musicAfter) / bedPeakL).coerceIn(0f, 1f)
            else 1f
        } else 1f
        val bedGain = levelGain * peakGain
        for (i in 0 until n) {
            val l = musicL[i] * duck + wetL[i] * bedGain
            val r = musicR[i] * duck + wetR[i] * bedGain
            musicL[i] = if (l.isFinite()) l else 0f
            musicR[i] = if (r.isFinite()) r else 0f
        }
        val bedAudible = bedGain > 1e-4f || atmosphereMixer.activeEventKind() >= 0 || atmosphereMixer.activeSphereKind() >= 0
        telemetry.atmoMusicPeak = musicPeak
        telemetry.atmoBedPeak = if (bedAudible) bedPeak * bedGain else 0f
        telemetry.atmoBedRms = if (bedAudible) bedRmsRaw * bedGain else 0f
        telemetry.atmoRenderedMask = if (bedAudible) atmosphereMixer.renderedMaskCopy() else 0
        telemetry.atmoDuckDb = if (duck < 0.9999f) 20f * kotlin.math.log10(duck) else 0f
        telemetry.atmoBlocks++
        return true
    }

    /**
     * v0.23: mixes the Cinematic stage bus into [musicL]/[musicR] BEFORE the safety limiter.
     * The music stays the priority: the stage bus is bounded by its own style ceiling, the
     * bounded duck is <= 1.2 dB, and if the sum would still exceed the pre-limiter headroom the
     * STAGE is scaled down for this block (never the music). Allocation-free.
     * @return true when the stage bus contributed audible samples.
     */
    private fun mixStageBeforeLimiter(musicL: FloatArray, musicR: FloatArray, n: Int): Boolean {
        if (!stage.isEnabled) return false
        return if (legacyStageV023) mixStageV023(musicL, musicR, n) else mixStageV024(musicL, musicR, n)
    }

    /** Historical v0.23 mix (kept bit for bit for the v0.23 A/B bench; known headroom guard mute bug). */
    private fun mixStageV023(musicL: FloatArray, musicR: FloatArray, n: Int): Boolean {
        stage.render(stageL, stageR, n)
        val bedPeak = stage.lastBlockPeak()
        val bedRms = stage.lastBlockRms()
        val voices = stage.activeVoices()
        if (bedPeak < 1e-6f && bedRms < 1e-6f) {
            // Reverb tail only / silence: no stage content, smooth release of any previous duck.
            telemetry.stageActiveVoices = voices
            if (stageSolo) {
                // Isolated bus listening (bench / diagnostics): the music is muted in the output in
                // every block, including the silent ones, so the soloed output is the stage bus only.
                java.util.Arrays.fill(musicL, 0, n, 0f)
                java.util.Arrays.fill(musicR, 0, n, 0f)
                return false
            }
            if (stageDuck < 0.9999f) {
                val coeff = 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.220f))
                for (i in 0 until n) {
                    stageDuck += (1f - stageDuck) * coeff
                    musicL[i] *= stageDuck; musicR[i] *= stageDuck
                }
                if (stageDuck > 0.9999f) stageDuck = 1f
            }
            return false
        }
        var musicPeak = 0f
        var musicSq = 0.0
        for (i in 0 until n) {
            val a = kotlin.math.abs(musicL[i]); if (a > musicPeak) musicPeak = a
            val b = kotlin.math.abs(musicR[i]); if (b > musicPeak) musicPeak = b
            musicSq += (musicL[i].toDouble() * musicL[i] + musicR[i].toDouble() * musicR[i]) * 0.5
        }
        val musicRms = kotlin.math.sqrt(musicSq / n)
        // Music priority: the stage bus RMS is capped at -7.5 dB (Cinematic) / -8.4 dB (Dreamscape)
        // relative to the music RMS. It can never dominate the music; the limiter is never asked to fix it.
        val relCeiling = when (stage.style()) {
            AtmosphereStyle.CINEMATIC -> 0.42f
            AtmosphereStyle.DREAMSCAPE -> 0.38f
            else -> 0.35f
        }
        var levelTarget = 1f
        if (bedRms > 1e-6f && musicRms > 2e-4f) {
            val maxBed = (musicRms * relCeiling).toFloat()
            if (bedRms > maxBed) levelTarget = (maxBed / bedRms).coerceIn(0.10f, 1f)
        }
        // Fast attack (35 ms) when a cue asks for more level than the music-priority ceiling allows,
        // slower release (250 ms): the bus RMS stays under its ceiling even on impact-like onsets.
        val levelTau = if (levelTarget < stageLevelGain) 0.035f else 0.250f
        val levelCoeff = 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * levelTau))
        stageLevelGain += (levelTarget - stageLevelGain) * levelCoeff
        if (kotlin.math.abs(levelTarget - stageLevelGain) < 1e-4f) stageLevelGain = levelTarget
        val bedGain0 = stageLevelGain
        val bedPeakL = bedPeak * bedGain0
        val maxDuckDb = if (stage.style() == AtmosphereStyle.DREAMSCAPE) 1.2f else 1.0f
        val minDuck = 10f.pow(-maxDuckDb / 20f)
        val duckLimit = 0.97f * 0.985f
        val need = if (bedPeakL > 1e-5f && musicPeak > 1e-5f && musicPeak + bedPeakL > duckLimit && musicPeak < 0.97f)
            ((duckLimit - bedPeakL) / musicPeak).coerceIn(minDuck, 1f) else 1f
        val duckCoeff = if (need < stageDuck) 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.012f))
            else 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.220f))
        stageDuck += (need - stageDuck) * duckCoeff
        val duck = stageDuck
        val musicAfter = musicPeak * duck
        val peakGain = if (bedPeakL > 1e-5f) {
            if (musicAfter >= duckLimit) 0f
            else if (musicAfter + bedPeakL > duckLimit) ((duckLimit - musicAfter) / bedPeakL).coerceIn(0f, 1f)
            else 1f
        } else 1f
        val bedGain = bedGain0 * peakGain
        val solo = stageSolo
        for (i in 0 until n) {
            val l = (if (solo) 0f else musicL[i] * duck) + stageL[i] * bedGain
            val r = (if (solo) 0f else musicR[i] * duck) + stageR[i] * bedGain
            musicL[i] = if (l.isFinite()) l else 0f
            musicR[i] = if (r.isFinite()) r else 0f
        }
        val audible = bedGain > 1e-4f
        telemetry.stageMusicPeak = musicPeak
        telemetry.stageBedPeak = if (audible) bedPeak * bedGain else 0f
        telemetry.stageBedRms = if (audible) bedRms * bedGain else 0f
        telemetry.stageDuckDb = if (duck < 0.9999f) 20f * kotlin.math.log10(duck) else 0f
        telemetry.stageActiveVoices = voices
        telemetry.stageBlocks++
        return audible
    }

    /**
     * v0.24 mix: the stage bus is never muted by the headroom guard. A smooth music peak envelope
     * drives a bounded linked duck (CINEMATIC <= 2.0 dB, DREAMSCAPE <= 2.5 dB, default <= 1.5 dB),
     * the stage RMS is bounded relative to the music RMS (0.55 / 0.60 / 0.45) and a residual peak
     * guard scales the STAGE only (floor 0.10, never zero) so the pre-limiter sum stays around
     * 0.985 FS. The final limiter remains a safety net. Allocation-free.
     */
    private fun mixStageV024(musicL: FloatArray, musicR: FloatArray, n: Int): Boolean {
        stage.render(stageL, stageR, n)
        val bedPeak = stage.lastBlockPeak()
        val bedRms = stage.lastBlockRms()
        val voices = stage.activeVoices()
        if (bedPeak < 1e-6f && bedRms < 1e-6f) {
            telemetry.stageActiveVoices = voices
            stageAppliedPeak = 0f
            if (stageSolo) {
                java.util.Arrays.fill(musicL, 0, n, 0f)
                java.util.Arrays.fill(musicR, 0, n, 0f)
                telemetry.stageMusicPeak = 0f; telemetry.stageBedRms = 0f; telemetry.stageBedPeak = 0f
                telemetry.stageDuckDb = 0f
                return false
            }
            if (stageDuck < 0.9999f) {
                val coeff = 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * 0.280f))
                for (i in 0 until n) {
                    stageDuck += (1f - stageDuck) * coeff
                    musicL[i] *= stageDuck; musicR[i] *= stageDuck
                }
                if (stageDuck > 0.9999f) stageDuck = 1f
            }
            stageMusicPeakEnv *= kotlin.math.exp(-n.toFloat() / (sampleRate * 0.250f))
            telemetry.stageMusicPeak = 0f; telemetry.stageBedRms = 0f; telemetry.stageBedPeak = 0f
            telemetry.stageDuckDb = if (stageDuck < 0.9999f) 20f * kotlin.math.log10(stageDuck) else 0f
            return false
        }
        var musicPeak = 0f
        var musicSq = 0.0
        for (i in 0 until n) {
            val a = kotlin.math.abs(musicL[i]); if (a > musicPeak) musicPeak = a
            val b = kotlin.math.abs(musicR[i]); if (b > musicPeak) musicPeak = b
            musicSq += (musicL[i].toDouble() * musicL[i] + musicR[i].toDouble() * musicR[i]) * 0.5
        }
        val musicRms = kotlin.math.sqrt(musicSq / n)
        val st = stage.style()
        // Music priority: stage RMS is capped at -5.2 dB (Cinematic) / -4.4 dB (Dreamscape) /
        // -6.9 dB (default) relative to the music RMS.
        val relCeiling = when (st) {
            AtmosphereStyle.CINEMATIC -> 0.55f
            AtmosphereStyle.DREAMSCAPE -> 0.60f
            else -> 0.45f
        }
        var levelTarget = 1f
        if (bedRms > 1e-6f && musicRms > 2e-4f) {
            val maxBed = (musicRms * relCeiling).toFloat()
            if (bedRms > maxBed) levelTarget = (maxBed / bedRms).coerceIn(0.10f, 1f)
        }
        val levelTau = if (levelTarget < stageLevelGain) 0.060f else 0.300f
        val levelCoeff = 1f - kotlin.math.exp(-n.toFloat() / (sampleRate * levelTau))
        stageLevelGain += (levelTarget - stageLevelGain) * levelCoeff
        if (kotlin.math.abs(levelTarget - stageLevelGain) < 1e-4f) stageLevelGain = levelTarget
        // Smooth music peak envelope: 4 ms attack, 250 ms release.
        val pkTau = if (musicPeak > stageMusicPeakEnv) 0.004f else 0.250f
        stageMusicPeakEnv += (musicPeak - stageMusicPeakEnv) * (1f - kotlin.math.exp(-n.toFloat() / (sampleRate * pkTau)))
        val bedGain0 = stageLevelGain
        val bedPeakL = bedPeak * bedGain0
        val maxDuckDb = when (st) {
            AtmosphereStyle.DREAMSCAPE -> 2.5f
            AtmosphereStyle.CINEMATIC -> 2.0f
            else -> 1.5f
        }
        val minDuck = 10f.pow(-maxDuckDb / 20f)
        val headroom = 0.985f
        val pe = stageMusicPeakEnv
        val need = if (pe > 1e-4f && bedPeakL > 1e-5f) ((headroom - bedPeakL) / pe).coerceIn(minDuck, 1f) else 1f
        val duckTau = if (need < stageDuck) 0.010f else 0.280f
        stageDuck += (need - stageDuck) * (1f - kotlin.math.exp(-n.toFloat() / (sampleRate * duckTau)))
        val duck = stageDuck
        // Residual peak guard: scales the STAGE only, with a floor (never a mute like v0.23).
        val room = headroom - musicPeak * duck
        val peakGain = if (bedPeakL > 1e-5f) (room / bedPeakL).coerceIn(0.10f, 1f) else 1f
        val bedGain = bedGain0 * peakGain
        val solo = stageSolo
        for (i in 0 until n) {
            val l = (if (solo) 0f else musicL[i] * duck) + stageL[i] * bedGain
            val r = (if (solo) 0f else musicR[i] * duck) + stageR[i] * bedGain
            musicL[i] = if (l.isFinite()) l else 0f
            musicR[i] = if (r.isFinite()) r else 0f
        }
        val audible = bedGain > 1e-4f
        stageAppliedPeak = if (audible) bedPeak * bedGain else 0f
        telemetry.stageMusicPeak = musicPeak
        telemetry.stageBedPeak = if (audible) bedPeak * bedGain else 0f
        telemetry.stageBedRms = if (audible) bedRms * bedGain else 0f
        telemetry.stageDuckDb = if (duck < 0.9999f) 20f * kotlin.math.log10(duck) else 0f
        telemetry.stageActiveVoices = voices
        telemetry.stageBlocks++
        return audible
    }

    private fun recordStageAfterLimiter(n: Int, limGrDb: Float) {
        if (!stage.isEnabled) return
        var outPeak = 0f
        for (i in 0 until n) {
            val a = kotlin.math.abs(stageL[i]); if (a > outPeak) outPeak = a
            val b = kotlin.math.abs(stageR[i]); if (b > outPeak) outPeak = b
        }
        @Suppress("UNUSED_VARIABLE") val stageOnly = outPeak
        telemetry.stageOutPeak = if (legacyStageV023) telemetry.stageBedPeak else stageAppliedPeak
        telemetry.stageLimiterGrDb = limGrDb
        telemetry.stageLastBlockNanos = System.nanoTime()
        if (limGrDb > 0.05f && telemetry.stageBedPeak > 1e-5f) telemetry.stageLimiterBlocks++
    }

    private fun silenceStageForBypass() {
        musicStage.clear()
        musicStageV026.clear()
        musicStageV027.clear()
        musicStageV028.clear()
        musicStageV029.clear()
        musicStageV030.clear()
        musicStageV031.clear()
        musicStageV032.clear()
        musicStageV033.clear()
        musicStageV034.clear()
        musicStageV035.clear()
        if (stage.isEnabled) stage.setEnabled(false)
        stageCueRead.set(stageCueWrite.get())
        stageDuck = 1f
        stageLevelGain = 1f
        stageMusicPeakEnv = 0f
        stageAppliedPeak = 0f
        stageSolo = false
        telemetry.stageActiveVoices = 0
        telemetry.stageBedRms = 0f; telemetry.stageBedPeak = 0f; telemetry.stageMusicPeak = 0f
        telemetry.stageOutPeak = 0f; telemetry.stageDuckDb = 0f; telemetry.stageLimiterGrDb = 0f
    }

    private fun recordAtmosphereAfterLimiter(outL: FloatArray, outR: FloatArray, n: Int, limGrDb: Float) {
        var outPeak = 0f
        for (i in 0 until n) {
            val a = kotlin.math.abs(outL[i]); if (a > outPeak) outPeak = a
            val b = kotlin.math.abs(outR[i]); if (b > outPeak) outPeak = b
        }
        telemetry.atmoOutPeak = outPeak
        telemetry.atmoLimiterGrDb = limGrDb
        telemetry.atmoLastBlockNanos = System.nanoTime()
        if (limGrDb > 0.05f) telemetry.atmoLimiterBlocks++
    }

    private fun silenceAtmosphereForBypass() {
        if (atmosphereMixer.isEnabled) atmosphereMixer.setEnabled(false)
        atmosphereMixer.clearSourceCharacter()
        atmoEventPending.set(null)
        atmoSpherePending.set(null)
        atmoDuck = 1f
        atmoLevelGain = 1f
        telemetry.atmoRenderedMask = 0
        telemetry.atmoBedRms = 0f; telemetry.atmoBedPeak = 0f; telemetry.atmoMusicPeak = 0f
        telemetry.atmoOutPeak = 0f; telemetry.atmoDuckDb = 0f; telemetry.atmoLimiterGrDb = 0f
    }

    private fun blendWet(workL: FloatArray, workR: FloatArray, dryL: FloatArray, dryR: FloatArray, n: Int, mix: Float, gain: Float) {
        val dryGain = 1f - mix
        if (mix >= 0.999f && gain == 1f) return
        for (i in 0 until n) {
            workL[i] = (dryL[i] * dryGain + workL[i] * mix) * gain
            workR[i] = (dryR[i] * dryGain + workR[i] * mix) * gain
        }
    }

    /** Same as [blendWet] but linearly ramps the wet mix from [mix0] to [mix1] across the block. */
    private fun blendWetRamp(
        workL: FloatArray, workR: FloatArray, dryL: FloatArray, dryR: FloatArray,
        n: Int, mix0: Float, mix1: Float, gain: Float,
    ) {
        if (mix0 == mix1) { blendWet(workL, workR, dryL, dryR, n, mix1, gain); return }
        val invN = 1f / n
        for (i in 0 until n) {
            val mix = mix0 + (mix1 - mix0) * (i * invN)
            val dryGain = 1f - mix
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
        if (blockNanos > telemetry.maxBlockNanos) telemetry.maxBlockNanos = blockNanos
        telemetry.avgBlockNanos = avgBlockNanos
        blockCounter++
        telemetry.blocks = blockCounter
        timeSec += n.toFloat() / sampleRate
        telemetry.timeSec = timeSec
    }
}
