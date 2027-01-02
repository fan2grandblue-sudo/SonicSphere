package com.sonicsphere.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Handler
import android.os.SystemClock
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.sonicsphere.audio.CaptureStatus
import com.sonicsphere.audio.CaptureTelemetry
import com.sonicsphere.audio.PlaybackMonitor
import com.sonicsphere.core.audio.CaptureDiagInput
import com.sonicsphere.core.audio.CaptureDiagnostics
import com.sonicsphere.core.audio.CaptureDiagnosticsEngine
import com.sonicsphere.core.audio.CaptureJournal
import com.sonicsphere.core.audio.CaptureReliability
import com.sonicsphere.core.audio.CaptureSnapshot
import com.sonicsphere.core.audio.CaptureStage
import com.sonicsphere.audio.DemoSynthSource
import com.sonicsphere.audio.DeviceMonitor
import com.sonicsphere.audio.ExternalCapture
import com.sonicsphere.audio.SensorHeadTracker
import com.sonicsphere.audio.SignalSource
import com.sonicsphere.audio.TestToneSource
import com.sonicsphere.audio.WavLoader
import com.sonicsphere.audio.WavSource
import com.sonicsphere.core.dsp.AutoEq
import com.sonicsphere.core.dsp.LoudnessMode
import com.sonicsphere.core.dsp.LoudnessSettings
import com.sonicsphere.core.dsp.OutputSettings
import com.sonicsphere.core.dsp.OutputSettingsCodec
import com.sonicsphere.core.engine.AutomationStack
import com.sonicsphere.core.engine.Conflict
import com.sonicsphere.core.engine.ConflictDetector
import com.sonicsphere.core.engine.EffectSpecs
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.engine.EngineTelemetry
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.engine.LayerVis
import com.sonicsphere.core.engine.OutputRoute
import com.sonicsphere.core.engine.SpatialSelection
import com.sonicsphere.core.mix.MixConfig
import com.sonicsphere.core.mix.MixFrame
import com.sonicsphere.core.mix.MixEngine
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.studio.BassMode
import com.sonicsphere.core.studio.ClarityMode
import com.sonicsphere.core.studio.StudioState
import com.sonicsphere.core.music.Track
import com.sonicsphere.music.MusicController
import com.sonicsphere.core.profiles.AutomationRuntimeState
import com.sonicsphere.core.profiles.ImportResult
import com.sonicsphere.core.profiles.Profile
import com.sonicsphere.core.profiles.ProfileCodec
import com.sonicsphere.core.profiles.ProfilePersistence
import com.sonicsphere.core.profiles.ProfileStore
import org.json.JSONObject
import com.sonicsphere.core.musicai.Clap2EmotionEngine
import com.sonicsphere.core.atmosphere.AtmosphereDiagnostics
import com.sonicsphere.core.atmosphere.AtmosphereEventKind
import com.sonicsphere.core.atmosphere.AtmosphereLibrary
import com.sonicsphere.core.atmosphere.AtmospherePlanSummary
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.stage.StageCueSpec
import com.sonicsphere.core.stage.StageMovement
import com.sonicsphere.core.stage.StagePlan
import com.sonicsphere.core.stage.StageSound
import com.sonicsphere.core.musicai.MusicAiSnapshot
import com.sonicsphere.core.smart.Atmosphere
import com.sonicsphere.core.smart.ContentClass
import com.sonicsphere.core.smart.SmartConfig
import com.sonicsphere.core.smart.SmartDecision
import com.sonicsphere.core.smart.SmartEngine
import com.sonicsphere.core.smart.SmartPersonality
import com.sonicsphere.core.smart.YamnetMusicModel
import com.sonicsphere.core.spatial.HeadTracking
import com.sonicsphere.core.spatial.HeadTrackingConfig
import com.sonicsphere.core.spatial.HeadTrackingMethod
import com.sonicsphere.core.spatial.HeadTrackingProcessor
import java.util.Random
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.math.max

/** Internal audio sources. */
enum class SourceKind(val label: String, val description: String) {
    DEMO_SYNTH("Démo synthé", "Morceau de démonstration généré localement (120 BPM) : le moteur traite un vrai flux qu'il produit lui-même."),
    TEST_TONE("Signal de test", "Sinusoïde pure générée localement pour vérifier le traitement et le bypass."),
    WAV_FILE("Fichier WAV", "Fichier WAV PCM importé sur l'appareil et lu par le moteur Sonic Sphere."),
    EXTERNAL_CAPTURE("Capture externe (bêta)", "Capture du son d'autres applications via AudioPlaybackCapture. Consentement requis, résultats variables (voir docs/ANDROID_AUDIO_COMPATIBILITY.md)."),
}

/** Snapshot of the live meters. */
data class Levels(
    val peak: Float = 0f,
    val rms: Float = 0f,
    val limiterGrDb: Float = 0f,
    val compressorGrDb: Float = 0f,
    val correlation: Float = 1f,
)

/** Information about the current audio output. */
data class OutputInfo(
    val route: OutputRoute = OutputRoute.UNKNOWN,
    val label: String = "—",
    val detectedRoute: OutputRoute = OutputRoute.UNKNOWN,
    val detectedLabel: String = "—",
    val override: OutputRoute? = null,
    val sampleRate: Int = 48000,
    val bufferFrames: Int = 0,
    val estimatedLatencyMs: Float = 0f,
    val lowLatencyRequested: Boolean = true,
    val lowLatencyGranted: Boolean = false,
)

/** Complete immutable UI state published by [EngineHub.state]. */
data class HubState(
    val serviceRunning: Boolean = false,
    val playing: Boolean = false,
    val sourceKind: SourceKind = SourceKind.DEMO_SYNTH,
    val bypass: Boolean = false,
    val activeMode: ModeId = ModeId.SPATIAL_3D,
    val activeModeName: String = "3D Spatial",
    val automation: String = "NONE",
    val masterIntensity: Float = 1f,
    val masterGainDb: Float = 0f,
    val layers: List<LayerConfig> = emptyList(),
    val conflicts: List<Conflict> = emptyList(),
    val customLayers: List<LayerConfig> = emptyList(),
    val mixScene: String = "",
    val mixNextScene: String = "",
    val mixInTransition: Boolean = false,
    val mixProgress: Float = 0f,
    val mixPaused: Boolean = false,
    val mixLocked: Boolean = false,
    val smartLocked: Boolean = false,
    val smartDecision: SmartDecision? = null,
    val levels: Levels = Levels(),
    val output: OutputInfo = OutputInfo(),
    val cpuPercent: Float = 0f,
    val avgBlockMs: Float = 0f,
    val captureStatus: CaptureStatus = CaptureStatus.NOT_STARTED,
    val captureMessage: String = "",
    val testToneHz: Float = 440f,
    val wavName: String = "",
    val energyMode: Boolean = false,
    val overlayEnabled: Boolean = false,
    /** True between the start request and the service confirmation (never shown as active). */
    val overlayStarting: Boolean = false,
    val overlayPermitted: Boolean = false,
    val activeProfileId: String? = null,
    val activeProfileName: String? = null,
    val mixConfig: MixConfig = MixConfig(),
    val smartConfig: SmartConfig = SmartConfig(),
    /** v0.20: live diagnostics of the SMART Immersive 2.0 chain (outside the audio thread). */
    val atmosphereDiag: AtmosphereDiagnostics = AtmosphereDiagnostics(),
    val autoEqReport: String = "",
    val autoEqPending: Boolean = false,
    val headEnabled: Boolean = false,
    val headMethod: HeadTrackingMethod = HeadTrackingMethod.SIMULATED,
    val headEffectiveMethod: HeadTrackingMethod = HeadTrackingMethod.SIMULATED,
    val headSensitivity: Float = 1f,
    val headYawDeg: Float = 0f,
    val headPitchDeg: Float = 0f,
    val headSensorAvailable: Boolean = false,
    val headSensorDetail: String? = null,
    val accentKey: String = "azure",
    val defaultVisualizer: String = "sonic_core",
    val visualMode: String = "detailed",
    val tutorialSeen: Boolean = false,
    val abStoredA: Boolean = false,
    val abStoredB: Boolean = false,
    val abActiveSlot: String = "",
    val studio: StudioState = StudioState(),
    val message: String = "",
    // v0.4 Plasma HTML interface: real engine values + persisted UI preferences.
    val beat: Float = 0f,
    val tempoBpm: Float = 0f,
    val tempoConfidence: Float = 0f,
    val quickBassDb: Float = 0f,
    val quickClarity: Float = 0f,
    val quickSpace: Float = 0f,
    val uiLang: String = "fr",
    val uiTheme: String = "dark",
    val rhythmSync: Boolean = true,
    val btDetect: Boolean = true,
    val studioWidener: Boolean = false,
    val studioWarmth: Boolean = false,
    // v0.5 local music player (real files decoded by Media3 and processed by the same EngineCore)
    val musicAvailable: Boolean = false,
    val musicActive: Boolean = false,
    val musicPlaying: Boolean = false,
    val musicBuffering: Boolean = false,
    val musicPreparing: Boolean = false,
    val musicTrackId: String? = null,
    val musicTitle: String = "",
    val musicArtist: String = "",
    val musicAlbum: String = "",
    val musicArtworkPath: String? = null,
    val musicPositionMs: Long = 0L,
    val musicDurationMs: Long = 0L,
    val musicIndex: Int = 0,
    val musicQueueSize: Int = 0,
    val musicQueueIds: List<String> = emptyList(),
    val musicQueueRevision: Long = 0L,
    val musicRepeat: String = "off",
    val musicShuffle: Boolean = false,
    val musicError: String = "",
    val musicImporting: Boolean = false,
    val musicImportMessage: String = "",
    val musicFormat: String = "—",
    val musicInputRate: Int = 0,
    val musicInputChannels: Int = 0,
    val musicBypassRate: Boolean = true,
    val libraryCount: Int = 0,
    val library: List<Track> = emptyList(),
    val libraryRevision: Long = 0L,
    val musicSort: String = "title",
    val abLoudnessMatch: Boolean = false,
    val musicPreferred: Boolean = false,
    // v0.7.2 independent software volume + loudness normalisation (real engine values).
    val volumePercent: Int = 100,
    val volumeMuted: Boolean = false,
    val volumeGainDb: Float = 0f,
    val volumeClipping: Boolean = false,
    val normMode: String = "OFF",
    val normEnabled: Boolean = false,
    val normTargetLufs: Float = -16f,
    val normIntensity: Float = 1f,
    val normTransitionMs: Int = 1000,
    val normPeakProtection: Boolean = true,
    val normMaxBoostDb: Float = 12f,
    val normMaxCutDb: Float = 18f,
    val normGainDb: Float = 0f,
    val normMeasuredLufs: Float = Float.NaN,
    val normMeasuredPeakDb: Float = -120f,
    val normSource: String = "",
    val limiterGrDb: Float = 0f,
    val bypassThroughLimiter: Boolean = false,
    /** v0.16: state and latest result of the real local music-emotion model (CLAP2-M + emotion42). */
    val musicAi: MusicAiSnapshot = MusicAiSnapshot(),
)

/** Diagnostics snapshot for the Diagnostic screen. */
data class DiagnosticsInfo(
    val androidSdk: Int,
    val device: String,
    val sampleRate: Int,
    val blockFrames: Int,
    val audioTrackFormat: String,
    val outputRoute: OutputRoute,
    val outputLabel: String,
    val estimatedLatencyMs: Float,
    val cpuPercent: Float,
    val avgBlockMs: Float,
    val blocksRendered: Long,
    val activeEffects: List<EffectType>,
    val serviceRunning: Boolean,
    val playing: Boolean,
    val captureStatus: CaptureStatus,
    val captureMessage: String,
    val conflicts: List<Conflict>,
    val lowLatencyRequested: Boolean,
    val lowLatencyGranted: Boolean,
)

/**
 * Singleton brain of Sonic Sphere: owns the engine, the playback loop, the
 * automation engines, the profile store and the published UI state.
 *
 * Threading: public methods may be called from any thread; all mutations of
 * the control state run on a single control thread. The audio thread only
 * touches [EngineCore.render], the signal source and the capture ring.
 */
class EngineHub private constructor(private val appContext: Context) {

    companion object {
        const val SAMPLE_RATE = 48000
        const val BLOCK_FRAMES = 256
        private const val TAG = "SonicHub"
        private const val PREFS = "sonic_sphere_prefs"
        private const val KEY_PROFILES = "profiles_json_v1"
        private const val KEY_OUTPUT_STATE = "output_state_v1"
        private const val MAX_WAV_BYTES = 48 * 1024 * 1024
        /** Maximum decoded stereo frames kept in memory (~125 s at 48 kHz; two float arrays = 48 MB). */
        private const val MAX_WAV_FRAMES = 6_000_000
        /** Duration of the spectral measurement used by Auto EQ. */
        private const val AUTO_EQ_ANALYSIS_MS = 1600L
        private val ACCENTS = setOf("azure", "nebula", "cyan", "ember")
        /** The 5 on-screen Studio EQ columns mapped to the 10-band Studio EQ (62 Hz, 250 Hz, 1 kHz, 4 kHz, 16 kHz). */
        val STUDIO_EQ_MAP: IntArray = intArrayOf(1, 3, 5, 7, 9)
        private val VISUALIZERS = setOf("sonic_core", "waveform", "spectrum", "particles", "orbital", "neural")
        private val VISUAL_MODES = setOf("detailed", "light", "off")

        @Volatile private var instance: EngineHub? = null

        fun init(context: Context) {
            if (instance == null) {
                synchronized(this) {
                    if (instance == null) instance = EngineHub(context.applicationContext)
                }
            }
        }

        fun get(): EngineHub = instance ?: throw IllegalStateException("EngineHub.init() must be called first")
        fun isInitialised(): Boolean = instance != null
    }

    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())

    // ------------------------------------------------------------------ profiles
    private val persistence = object : ProfilePersistence {
        override fun load(): String? = prefs.getString(KEY_PROFILES, null)
        override fun save(json: String) {
            prefs.edit().putString(KEY_PROFILES, json).apply()
        }
    }
    val profileStore = ProfileStore(persistence)
    private val _profiles = kotlinx.coroutines.flow.MutableStateFlow(profileStore.all())
    val profiles: kotlinx.coroutines.flow.StateFlow<List<Profile>> = _profiles

    // ------------------------------------------------------------------ engine
    val engine = EngineCore(SAMPLE_RATE, 2048)
    val telemetry: EngineTelemetry get() = engine.telemetry
    // v0.28: enableSpatialV028 = true -> the three SMART identities drive the EXISTING spatial
    // engines on the whole bass-free music (MusicSpatialStageV028: orbite binaurale, largeur
    // Immersive, profondeur/réverbération, basses indépendantes); no added sound is rendered.
    // v0.25 and v0.26 are kept in the code and their tests, but not used by the app path.
    val smart = SmartEngine(SAMPLE_RATE, enableSpatialV025 = false, enableSpatialV026 = false, enableSpatialV028 = false, enableSpatialV029 = false, enableSpatialV030 = false, enableSpatialV031 = false, enableSpatialV033 = false, enableSpatialV034 = false, enableSpatialV036 = false, enableSpatialV038 = false, enableSpatialV040 = false, enableSpatialV041 = false, enableSpatialV042 = true).also {
        it.aiHost.attach(YamnetMusicModel(appContext))
        // v0.16: real local music-emotion model (CLAP2-M int8 + emotion42), loaded lazily off the audio thread.
        it.musicAi.attach(Clap2EmotionEngine(appContext))
    }
    val mix = MixEngine(Random())
    /** v0.5 local music player: library + Media3 MediaController bound to MusicService. */
    val music: MusicController = MusicController(appContext) { onMusicChanged() }

    val control: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "sonic-control").apply { isDaemon = true }
    }

    // v0.35: offline multi-format pre-analysis (WAV / MP3 / M4A) on the common chain
    // Decoder -> PCM normalise -> Music Analyzer -> Spatial Score -> timeline, with a persisted
    // cache invalidated by content fingerprint. Runs on its own background thread (never the
    // control tick, never the audio thread); a new schedule cancels the previous analysis and
    // file reading is streaming (no full-PCM load).
    private val scoreExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "sonic-score-preview").apply { isDaemon = true }
    }
    @Volatile private var scoreRequestId: Long = 0L
    @Volatile private var scorePendingV035: com.sonicsphere.core.stage.SpatialScoreV030? = null
    @Volatile private var timelinePendingV035: com.sonicsphere.core.stage.PredictiveTimelineV035? = null
    @Volatile private var scorePendingKey: String? = null
    @Volatile private var scoreStatus: String = "aucun score (analyse temps reel)"
    @Volatile private var scoreProgressV035: Float = 0f
    @Volatile private var scoreInfoV035: String = ""
    @Volatile private var scoreDoneV035: Boolean = false
    @Volatile private var scoreEventsV035: Int = 0
    private var scoreAppliedKey: String? = null
    private val scoreCacheV035 by lazy {
        com.sonicsphere.core.stage.SpatialScoreCacheV035(java.io.File(appContext.filesDir, com.sonicsphere.core.stage.MultiformatPreanalysisV035.CACHE_DIR_NAME), 32)
    }
    // v0.35 lookahead (external sources): configurable profile + automatic real-time fallback
    // and re-arm, route/seek/track flush, stale anticipation reset.
    @Volatile private var lookaheadProfileSettingV035: com.sonicsphere.core.stage.LookaheadProfileV035 = com.sonicsphere.core.stage.LookaheadProfileV035.RECOMMENDED
    private var lookaheadDesiredV035: com.sonicsphere.core.stage.LookaheadProfileV035 = com.sonicsphere.core.stage.LookaheadProfileV035.OFF
    private var lookaheadRearmPendingV035: Boolean = false
    private var lookaheadFallbackActiveV035: Boolean = false
    private var lookaheadFallbackAtMsV035: Long = 0L
    private var lookaheadLastUnderrunsV035: Long = 0L
    private var lastLookaheadRouteV035: String = ""
    private var lastLookaheadPosMs: Long = -1L
    private var lastLookaheadPosAtMs: Long = 0L
    private var lookaheadFlushPendingV035: Boolean = false
    private val lookaheadAutoV035 = com.sonicsphere.core.stage.LookaheadAutoFallbackV036()

    private fun scheduleScorePreanalysis(trackId: String) {
        val track = music.library.track(trackId)
        val req = ++scoreRequestId
        scorePendingV035 = null; timelinePendingV035 = null; scorePendingKey = null; scoreAppliedKey = null
        scoreProgressV035 = 0f; scoreDoneV035 = false; scoreEventsV035 = 0; scoreInfoV035 = ""
        if (track == null || track.uri.isBlank()) {
            scoreStatus = "source externe / flux non accessible : prelecture circulaire (lookahead) + analyse temps reel"
            return
        }
        val uri = Uri.parse(track.uri)
        val display = com.sonicsphere.core.stage.AndroidAudioSourceV035.displayName(appContext, uri)
        scoreStatus = "pre-analyse en cours ($display)..."
        try {
            scoreExecutor.submit {
                var src: com.sonicsphere.core.stage.PcmSourceV035? = null
                try {
                    val fp = com.sonicsphere.core.stage.AndroidAudioSourceV035.fingerprint(appContext, uri, track.id)
                    val res = com.sonicsphere.core.stage.MultiformatPreanalysisV035.analyzeOrLoad(
                        trackKey = track.id,
                        fingerprint = fp,
                        cache = scoreCacheV035,
                        sourceProvider = {
                            com.sonicsphere.core.stage.AndroidAudioSourceV035.open(appContext, uri, track.id).also { src = it }
                        },
                        cancelled = { req != scoreRequestId },
                        onProgress = { p ->
                            if (req == scoreRequestId) {
                                scoreProgressV035 = p
                                scoreStatus = "pre-analyse en cours ($display) ${(p * 100f).toInt()} %"
                            }
                        },
                    )
                    if (req == scoreRequestId) {
                        if (res.timeline.events.isNotEmpty() || res.score.events.isNotEmpty()) {
                            scorePendingV035 = res.score
                            timelinePendingV035 = res.timeline
                            scorePendingKey = track.id
                            scoreEventsV035 = res.timeline.events.size
                            scoreInfoV035 = res.summary()
                            scoreProgressV035 = 1f
                            scoreStatus = if (res.cacheHit) "cache : ${res.summary()}"
                            else "prete en ${res.analysisMs} ms : ${res.summary()}"
                        } else {
                            scoreStatus = "analyse vide ou fichier non decodable : analyse temps reel"
                        }
                    }
                } catch (e: com.sonicsphere.core.stage.PreanalysisCancelledV035) {
                    if (req == scoreRequestId) scoreStatus = "pre-analyse annulee : analyse temps reel"
                } catch (e: com.sonicsphere.core.stage.UnsupportedAudioCodecV035) {
                    if (req == scoreRequestId) scoreStatus = "codec non pris en charge (${e.codec}) : analyse temps reel"
                } catch (e: Exception) {
                    if (req == scoreRequestId) scoreStatus = "pre-analyse impossible (${e.javaClass.simpleName}) : analyse temps reel"
                } finally {
                    runCatching { src?.close() }
                }
            }
        } catch (e: Exception) { scoreStatus = "pre-analyse non planifiee : analyse temps reel" }
    }

    /** v0.30: last score pre-analysis status (diagnostics/tests). */
    fun scorePreanalysisStatus(): String = scoreStatus
    fun scorePreanalysisProgressV035(): Float = scoreProgressV035
    fun scorePreanalysisInfoV035(): String = scoreInfoV035

    /** v0.35: user-selectable lookahead profile for external sources (OFF / 0.5 / 1 / 2 / 3 s). */
    fun setLookaheadProfileV035(p: com.sonicsphere.core.stage.LookaheadProfileV035) {
        lookaheadProfileSettingV035 = p
        lookaheadFallbackActiveV035 = false
        lookaheadFallbackAtMsV035 = 0L
        lookaheadLastUnderrunsV035 = 0L
        lookaheadRearmPendingV035 = p != com.sonicsphere.core.stage.LookaheadProfileV035.OFF
    }

    /** v0.35: snapshot for the discreet status row of the existing SMART screen. */
    fun lookaheadUiStateV035(): com.sonicsphere.core.stage.LookaheadUiStateV035 {
        val snap = music.snapshot
        val external = lastSmartTrackId == null && (playing || snap.playing)
        val st = engine.lookaheadStatsV035()
        val desired = lookaheadDesiredV035
        val streamCue = smart.lookaheadStreamV035
        val streamPred = streamCue != null && streamCue.source == "stream" && streamCue.confidence >= 0.25f && !streamCue.fallbackRealtime
        val timelinePred = scoreAppliedKey != null && scoreEventsV035 > 0
        return com.sonicsphere.core.stage.LookaheadUiStateV035(
            profile = lookaheadProfileSettingV035,
            externalSource = external,
            active = external && desired != com.sonicsphere.core.stage.LookaheadProfileV035.OFF && st.state == "actif" && !lookaheadFallbackActiveV035,
            delayMs = st.effectiveDelaySamples * 1000 / SAMPLE_RATE,
            plannedDelayMs = desired.delayMs,
            state = if (lookaheadFallbackActiveV035) "repli temps reel (auto)" else st.state,
            anticipationAvailable = streamPred || timelinePred,
            realtimeOnly = desired == com.sonicsphere.core.stage.LookaheadProfileV035.OFF || lookaheadFallbackActiveV035 || st.state == "repli temps reel",
            fallbackAuto = lookaheadFallbackActiveV035,
            captureUnavailable = snap.trackId == null && (captureStatus == com.sonicsphere.audio.CaptureStatus.ERROR || captureStatus == com.sonicsphere.audio.CaptureStatus.UNSUPPORTED),
            rearming = lookaheadRearmPendingV035,
            preanalysisDone = scoreAppliedKey != null && scoreAppliedKey == lastSmartTrackId,
            preanalysisStatus = scoreStatus,
            preanalysisProgressPct = (scoreProgressV035 * 100f).toInt(),
            preanalysisEvents = scoreEventsV035,
        )
    }

    // ------------------------------------------------------------------ control state (control thread only)
    // Read by the audio thread (SMART analysis gate), hence @Volatile.
    @Volatile private var automation: String = "NONE" // NONE | MIX | SMART
    /** Persisted MIX runtime state (scene, pause, lock); never restarts audio playback by itself. */
    private var automationState: AutomationRuntimeState = AutomationRuntimeState()
    private var lastPersistedMixScene: Int = -1
    private var lastPersistedMixPaused: Boolean = false
    private var lastPersistedMixLocked: Boolean = false
    private var activeMode: ModeId = ModeId.SPATIAL_3D
    private var customLayers: List<LayerConfig> = defaultCustomLayers()
    private var masterIntensity: Float = 1f
    private var masterGainDb: Float = 0f
    private var bypass: Boolean = false
    private var activeProfileId: String? = null
    private var activeProfileName: String? = null
    private var smartDecision: SmartDecision? = null
    private var smartConfig: SmartConfig = SmartConfig()
    private var mixConfig: MixConfig = MixConfig()
    private var sourceKind: SourceKind = SourceKind.DEMO_SYNTH
    private var testToneHz: Float = 440f
    private var wavName: String = ""
    private var energyMode: Boolean = false
    private var overlayEnabled: Boolean = false
    private var overlayStarting: Boolean = false
    // Head tracking (see core/spatial/HeadTracking.kt): phone sensors are only an approximation.
    private var headEnabled: Boolean = false
    private var headMethod: HeadTrackingMethod = HeadTrackingMethod.SIMULATED
    private var headSensitivity: Float = 1f
    @Volatile private var headYawDeg: Float = 0f
    @Volatile private var headPitchDeg: Float = 0f
    private var headSensorDetail: String? = null
    private val headProcessor = HeadTrackingProcessor()
    private var headTracker: SensorHeadTracker? = null
    private var headSensorRunning: Boolean = false
    private var accentKey: String = "azure"
    private var defaultVisualizer: String = "sonic_core"
    private var visualMode: String = "detailed"
    private var tutorialSeen: Boolean = false
    private var abA: List<LayerConfig>? = null
    private var abB: List<LayerConfig>? = null
    private var abActiveSlot: String = ""
    private var abABypass: Boolean = false
    private var abBBypass: Boolean = false
    private var studio: StudioState = StudioState()
    private var studioWidener: Boolean = false
    private var studioWarmth: Boolean = false
    private var quickBassDb: Float = 0f
    private var quickClarity: Float = 0f
    private var quickSpace: Float = 0f
    private var uiLang: String = "fr"
    private var uiTheme: String = "dark"
    private var rhythmSync: Boolean = true
    private var btDetect: Boolean = true
    private var outputOverride: OutputRoute? = null
    private var preferLowLatency: Boolean = true
    private var message: String = ""
    // v0.7.2: independent software volume + loudness normalisation (persisted as one payload).
    @Volatile private var volumePercent: Int = 100
    @Volatile private var volumeMuted: Boolean = false
    @Volatile private var loudnessSettings: LoudnessSettings = LoudnessSettings()
    private val loudnessPrefs: SharedPreferences = appContext.getSharedPreferences("sonic_sphere_loudness", Context.MODE_PRIVATE)
    private var lastLoudnessTrackId: String? = null
    private var lastCacheSaveMs: Long = 0L
    @Volatile private var autoEqPending: Boolean = false
    private var autoEqDeadlineMs: Long = 0L
    private var autoEqReport: String = ""

    private var lastStaticSig: String = ""
    private var lastMixSig: String = ""
    private var lastMixFrame: com.sonicsphere.core.mix.MixFrame? = null
    private var lastSmartSig: String = ""
    private var lastAtmoPushed: Boolean = false
    // v0.20 SMART Immersive 2.0 diagnostics (control thread snapshots).
    private val diagTargetMix = FloatArray(AtmosphereLibrary.SIZE)
    // v0.23 Cinematic stage bus: pending cues scheduled by the director + diagnostics.
    // Time-ordered (earliest atMs first, seed breaks ties): a late event is never queued behind a later scene cue.
    private val stageCueQueue = java.util.PriorityQueue<StageCueSpec>(compareBy<StageCueSpec> { it.atMs }.thenBy { it.seed })
    private var stageQueueStyle: AtmosphereStyle? = null
    private var lastStagePushed = false
    // v0.25: no added-sound bus (noise bed, cue, sound library) runs on the SMART path. The legacy
    // code stays below for the v0.20-v0.24 contracts and benches, never executed.
    private val legacyAddedSoundBuses = false
    private var diagLastV025Blocks = 0L
    private var v025StrippedLayers = ""
    private var diagLastStageCuesPlayed = 0L
    private var diagLastStageRenderedSound = ""
    private var diagLastStageRenderedMovement = ""
    private var diagLastStageRenderedAtMs = 0L
    private val diagSmoothMix = FloatArray(AtmosphereLibrary.SIZE)
    private var atmosphereDiag = AtmosphereDiagnostics()
    private var diagLastLimiterBlocks = 0L
    private var diagLastActiveBlocks = 0L
    private var diagLimiterPct = 0f
    private var diagLastEventsPlayed = 0L
    private var diagLastRenderedEvent = ""
    private var diagLastRenderedEventAtMs = 0L
    private var diagLastSpherePlayed = 0L
    private var diagLastRenderedSphere = ""
    private var diagLastRenderedSphereAtMs = 0L
    private var diagLastEnabled = false
    private var lastSmartTrackId: String? = null
    private var lastLayersForConflicts: List<LayerConfig>? = null
    private var conflicts: List<Conflict> = emptyList()
    private var effectiveLayers: List<LayerConfig> = emptyList()
    private var beatPulse: Float = 0f
    private var lastStateEmitMs: Long = 0L

    // ------------------------------------------------------------------ playback state (shared with audio thread)
    @Volatile private var playing: Boolean = false
    @Volatile private var playback: PlaybackThread? = null
    @Volatile private var sourceKindVolatile: SourceKind = SourceKind.DEMO_SYNTH
    @Volatile private var pendingSource: SignalSource? = null
    @Volatile private var capture: ExternalCapture? = null
    @Volatile private var captureStatus: CaptureStatus = CaptureStatus.NOT_STARTED
    @Volatile private var captureMessage: String = ""
    // v0.9 capture diagnostic: each stage of the pipeline is tracked separately.
    @Volatile private var captureRequested: Boolean = false
    @Volatile private var captureConsentGranted: Boolean = false
    @Volatile private var captureServiceForeground: Boolean = false
    @Volatile private var captureServiceError: String = ""
    @Volatile private var captureInitAttempted: Boolean = false
    @Volatile private var captureRecordInitError: String = ""
    @Volatile private var captureStartMs: Long = 0L
    @Volatile private var captureInterrupted: Boolean = false
    @Volatile private var lastCaptureTelemetry: CaptureTelemetry = CaptureTelemetry()
    @Volatile private var lastCaptureDspRenderAtMs: Long = 0L
    @Volatile private var lastCaptureOutputWriteAtMs: Long = 0L
    @Volatile private var captureDspPeak: Float = 0f
    @Volatile private var serviceRunning: Boolean = false
    @Volatile private var trackFormatLabel: String = "—"
    @Volatile private var trackLatencyMs: Float = 0f
    @Volatile private var trackBufferFrames: Int = 0
    @Volatile private var trackLowLatencyGranted: Boolean = false
    @Volatile private var currentRoute: OutputRoute = OutputRoute.UNKNOWN
    @Volatile private var currentRouteLabel: String = "—"
    @Volatile private var lastServiceUpdateMs: Long = 0L

    private var mediaProjection: MediaProjection? = null
    private var demoSynth: DemoSynthSource? = null
    private var testTone: TestToneSource? = null
    private var wavResampled: WavSource? = null

    private var audioFocusRequest: AudioFocusRequest? = null
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val playbackMonitor = PlaybackMonitor(appContext)
    private val deviceMonitor = DeviceMonitor(appContext) { route, label ->
        val previous = currentRoute
        currentRoute = route
        currentRouteLabel = label
        post {
            // Optional Bluetooth headphone detection: applies the real Headphone Adapt mode once per connection.
            if (btDetect && route == OutputRoute.BLUETOOTH && previous != OutputRoute.BLUETOOTH && automation == "NONE" && activeMode != ModeId.ORIGINAL && activeMode != ModeId.CUSTOM && activeMode != ModeId.HEADPHONE_ADAPT) {
                activeMode = ModeId.HEADPHONE_ADAPT
                activeProfileId = null
                activeProfileName = null
                bypass = false
                message = "Casque Bluetooth connecté : mode Headphone Adapt activé"
            }
            lastStaticSig = ""; lastSmartSig = ""; tick()
        }
    }

    private val _state = kotlinx.coroutines.flow.MutableStateFlow(HubState())
    val state: kotlinx.coroutines.flow.StateFlow<HubState> = _state

    init {
        loadSettings()
        headSensorDetail = try { SensorHeadTracker.describe(appContext) } catch (_: Throwable) { null }
        if (headMethod != HeadTrackingMethod.SIMULATED && !HeadTracking.isAvailable(headMethod, headSensorDetail)) {
            headMethod = HeadTrackingMethod.SIMULATED
        }
        headTracker = SensorHeadTracker(appContext) { yaw, pitch, dt -> onHeadOrientation(yaw, pitch, dt) }
        applyHeadTrackingLocked()
        deviceMonitor.start()
        currentRoute = deviceMonitor.currentRoute().first
        currentRouteLabel = deviceMonitor.currentRoute().second
        if (appContext.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            captureStatus = CaptureStatus.NEEDS_PERMISSION
            captureMessage = "Permission micro (RECORD_AUDIO) requise pour la capture externe."
        }
        buildInternalSource()
        // Restart the persisted automation engine (MIX/SMART) so the saved choice is really active.
        // This restores the configuration only: audio playback still needs an explicit user action.
        if (automation == "MIX") {
            mix.updateConfig(mixConfig)
            val now = nowMs()
            val scene = automationState.mixSceneIndex.coerceIn(0, max(0, mixConfig.scenes.size - 1))
            mix.start(now, scene)
            if (automationState.mixPaused) mix.pause(now)
            if (automationState.mixLocked) mix.lock(now)
            lastPersistedMixScene = scene
            lastPersistedMixPaused = automationState.mixPaused
            lastPersistedMixLocked = automationState.mixLocked
        } else if (automation == "SMART") {
            smart.updateConfig(smartConfig)
            smart.reset()
        }
        control.scheduleWithFixedDelay({ safeTick() }, 0, 50, TimeUnit.MILLISECONDS)
    }

    private fun loadSettings() {
        energyMode = prefs.getBoolean("energy_mode", false)
        // Persisted automation mode (MIX/SMART) is restored so the user's choice survives a restart.
        // Engine objects are (re)started in init() after loadSettings().
        automation = SpatialSelection.normalizeAutomation(runCatching { prefs.getString("automation", "NONE") }.getOrNull())
        preferLowLatency = prefs.getBoolean("prefer_low_latency", true)
        // The overlay service is not restarted with the process: its live state always starts as disabled.
        overlayEnabled = false
        sourceKind = runCatching { SourceKind.valueOf(prefs.getString("source_kind", SourceKind.DEMO_SYNTH.name) ?: SourceKind.DEMO_SYNTH.name) }.getOrDefault(SourceKind.DEMO_SYNTH)
        // Capture needs a fresh consent and a WAV must be re-imported: never restore them silently.
        if (sourceKind == SourceKind.EXTERNAL_CAPTURE || sourceKind == SourceKind.WAV_FILE) sourceKind = SourceKind.DEMO_SYNTH
        testToneHz = prefs.getFloat("test_tone_hz", 440f).coerceIn(40f, 4000f)
        masterIntensity = prefs.getFloat("master_intensity", 1f).coerceIn(0f, 1.5f)
        masterGainDb = prefs.getFloat("master_gain_db", 0f).coerceIn(-12f, 12f)
        val overrideName = prefs.getString("output_override", null)
        outputOverride = if (overrideName == null) null else runCatching { OutputRoute.valueOf(overrideName) }.getOrNull()
        val modeName = prefs.getString("active_mode", ModeId.SPATIAL_3D.name) ?: ModeId.SPATIAL_3D.name
        activeMode = runCatching { ModeId.valueOf(modeName) }.getOrDefault(ModeId.SPATIAL_3D)
        bypass = prefs.getBoolean("bypass", false)
        // Persisted CUSTOM layers and automation settings must survive an app restart.
        prefs.getString("custom_layers", null)?.let { stored ->
            ProfileCodec.decodeLayers(stored)?.let { if (it.isNotEmpty()) customLayers = it }
        }
        prefs.getString("mix_config", null)?.let { stored -> ProfileCodec.decodeMixStored(stored)?.let { mixConfig = it } }
        prefs.getString("smart_config", null)?.let { stored -> ProfileCodec.decodeSmartStored(stored)?.let { smartConfig = it } }
        // Runtime state of MIX (scene, pause, lock). Corrupted or unknown data falls back to defaults.
        automationState = prefs.getString("automation_state", null)
            ?.let { runCatching { ProfileCodec.decodeAutomationState(it) }.getOrNull() }
            ?: AutomationRuntimeState()
        headEnabled = prefs.getBoolean("head_enabled", false)
        headMethod = HeadTrackingMethod.fromKey(prefs.getString("head_method", HeadTrackingMethod.SIMULATED.key))
        headSensitivity = prefs.getFloat("head_sensitivity", 1f).coerceIn(HeadTrackingProcessor.MIN_SENSITIVITY, HeadTrackingProcessor.MAX_SENSITIVITY)
        headProcessor.sensitivity = headSensitivity
        accentKey = prefs.getString("accent_key", "azure") ?: "azure"
        defaultVisualizer = prefs.getString("default_visualizer", "sonic_core") ?: "sonic_core"
        visualMode = prefs.getString("visual_mode", "detailed") ?: "detailed"
        tutorialSeen = prefs.getBoolean("tutorial_seen", false)
        prefs.getString("ab_a", null)?.let { stored -> ProfileCodec.decodeLayers(stored)?.let { l -> if (l.isNotEmpty()) abA = l } }
        prefs.getString("ab_b", null)?.let { stored -> ProfileCodec.decodeLayers(stored)?.let { l -> if (l.isNotEmpty()) abB = l } }
        abABypass = prefs.getBoolean("ab_a_bypass", false)
        abBBypass = prefs.getBoolean("ab_b_bypass", false)
        studio = StudioState.decode(prefs.getString("studio_state", null))
        studioWidener = prefs.getBoolean("studio_widener", false)
        studioWarmth = prefs.getBoolean("studio_warmth", false)
        quickBassDb = prefs.getFloat("quick_bass", 0f).coerceIn(0f, 12f)
        quickClarity = prefs.getFloat("quick_clarity", 0f).coerceIn(0f, 1f)
        quickSpace = prefs.getFloat("quick_space", 0f).coerceIn(0f, 1f)
        uiLang = prefs.getString("ui_lang", "fr") ?: "fr"
        uiTheme = prefs.getString("ui_theme", "dark") ?: "dark"
        rhythmSync = prefs.getBoolean("rhythm_sync", true)
        btDetect = prefs.getBoolean("bt_detect", true)
        abActiveSlot = ""
        sourceKindVolatile = sourceKind
        // v0.7.2: restore software volume + loudness settings without starting playback.
        OutputSettingsCodec.decode(prefs.getString(KEY_OUTPUT_STATE, null))?.let { saved ->
            val s = saved.sanitized()
            volumePercent = s.volumePercent
            volumeMuted = s.muted
            loudnessSettings = s.loudness
        }
        applyOutputToEngineLocked()
    }

    /** Pushes the persisted output settings to the engine (control thread). */
    private fun applyOutputToEngineLocked() {
        engine.setLoudness(loudnessSettings)
        engine.setVolume(volumePercent, volumeMuted)
    }

    private fun saveOutputLocked() {
        val payload = OutputSettingsCodec.encode(OutputSettings(volumePercent, volumeMuted, loudnessSettings))
        prefs.edit().putString(KEY_OUTPUT_STATE, payload).apply()
    }

    private fun saveSettings() {
        prefs.edit()
            .putBoolean("energy_mode", energyMode)
            .putBoolean("prefer_low_latency", preferLowLatency)
            .putString("source_kind", sourceKind.name)
            .putFloat("test_tone_hz", testToneHz)
            .putFloat("master_intensity", masterIntensity)
            .putFloat("master_gain_db", masterGainDb)
            .putString("output_override", outputOverride?.name)
            .putString("active_mode", activeMode.name)
            .putBoolean("bypass", bypass)
            .putString("custom_layers", ProfileCodec.encodeLayers(customLayers))
            .putString("mix_config", ProfileCodec.encodeMix(mixConfig))
            .putString("smart_config", ProfileCodec.encodeSmart(smartConfig))
            .putBoolean("head_enabled", headEnabled)
            .putString("head_method", headMethod.key)
            .putFloat("head_sensitivity", headSensitivity)
            .putString("accent_key", accentKey)
            .putString("default_visualizer", defaultVisualizer)
            .putString("visual_mode", visualMode)
            .putBoolean("tutorial_seen", tutorialSeen)
            .putString("ab_a", abA?.let { ProfileCodec.encodeLayers(it) })
            .putString("ab_b", abB?.let { ProfileCodec.encodeLayers(it) })
            .putBoolean("ab_a_bypass", abABypass)
            .putBoolean("ab_b_bypass", abBBypass)
            .putString("studio_state", studio.encode())
            .putBoolean("studio_widener", studioWidener)
            .putBoolean("studio_warmth", studioWarmth)
            .putFloat("quick_bass", quickBassDb)
            .putFloat("quick_clarity", quickClarity)
            .putFloat("quick_space", quickSpace)
            .putString("ui_lang", uiLang)
            .putString("ui_theme", uiTheme)
            .putBoolean("rhythm_sync", rhythmSync)
            .putBoolean("bt_detect", btDetect)
            .putString("automation", automation)
            .putString("automation_state", ProfileCodec.encodeAutomationState(automationState))
            .putString(KEY_OUTPUT_STATE, OutputSettingsCodec.encode(OutputSettings(volumePercent, volumeMuted, loudnessSettings)))
            .apply()
    }

    private fun defaultCustomLayers(): List<LayerConfig> = Modes.spec(ModeId.SPATIAL_3D).layers

    // ------------------------------------------------------------------ helpers
    private fun nowMs(): Long = System.nanoTime() / 1_000_000L

    /** Runs [block] on the control thread (immediately if already there). */
    fun post(block: () -> Unit) {
        if (control.isShutdown) return
        try {
            control.execute {
                try { block() } catch (t: Throwable) { Log.e(TAG, "control task failed", t) }
            }
        } catch (_: Exception) { /* executor shut down */ }
    }

    private fun safeTick() {
        try { tick() } catch (t: Throwable) { Log.e(TAG, "tick failed", t) }
    }

    private fun effectiveRoute(): OutputRoute = outputOverride ?: currentRoute

    private fun staticLayersFor(mode: ModeId, route: OutputRoute): List<LayerConfig> =
        if (mode == ModeId.CUSTOM) customLayers else Modes.adaptForRoute(Modes.spec(mode), route)

    /** Home "Bass / Clarity / Space" quick controls: real DSP layers appended to the active mode. */
    private fun withQuickLayers(base: List<LayerConfig>): List<LayerConfig> =
        AutomationStack.withQuickLayers(base, quickBassDb, quickClarity, quickSpace)

    private fun compileParams(layers: List<LayerConfig>, layerBypass: Boolean, label: String): EngineParams {
        val limiter = layers.firstOrNull { it.type == EffectType.LIMITER && it.enabled }
        val ceiling = limiter?.let { (0.97f + (it.param("ceiling", 0.97f) - 0.97f) * it.mix.coerceIn(0f, 1f)) } ?: 0.97f
        val release = limiter?.param("release", 140f) ?: 140f
        return EngineParams(
            layers = layers,
            bypass = layerBypass,
            masterGainDb = masterGainDb,
            masterIntensity = masterIntensity,
            limiterCeiling = ceiling.coerceIn(0.5f, 0.98f),
            limiterReleaseMs = release.coerceIn(30f, 400f),
            sourceLabel = label,
            abLoudnessMatch = music.snapshot.loudnessMatch,
        )
    }

    private fun layersSignature(modeKey: String, layers: List<LayerConfig>, b: Boolean): String {
        val sb = StringBuilder(64 + layers.size * 48)
        sb.append(modeKey).append('|').append(b).append('|').append(masterIntensity).append('|').append(masterGainDb).append('|').append(effectiveRoute()).append("|lm=").append(music.snapshot.loudnessMatch)
        for (l in layers) {
            sb.append('|').append(l.id).append(',').append(l.type).append(',').append(l.enabled).append(',').append(l.mix).append(',').append(l.gainDb)
            if (l.params.isNotEmpty()) {
                for ((k, v) in l.params.toSortedMap()) sb.append(',').append(k).append('=').append(v)
            }
        }
        return sb.toString()
    }

    private fun updateConflictsIfNeeded(layers: List<LayerConfig>) {
        if (layers !== lastLayersForConflicts) {
            lastLayersForConflicts = layers
            conflicts = ConflictDetector.analyze(layers)
        }
    }

    /** Quantised signature of an artistic plan: the engine is only recompiled on meaningful steps. */
    private fun artisticSignature(key: String, layers: List<LayerConfig>, b: Boolean): String {
        val sb = StringBuilder(96 + layers.size * 64)
        sb.append(key).append('|').append(b).append('|').append((masterIntensity * 10).toInt()).append('|').append(effectiveRoute())
        for (l in layers) {
            sb.append('|').append(l.id).append(',').append(l.type).append(',').append(l.enabled)
                .append(',').append((l.mix * 200).toInt()).append(',').append((l.gainDb * 10).toInt())
            if (l.params.isNotEmpty()) {
                for ((k, v) in l.params.toSortedMap()) sb.append(',').append(k).append('=').append(Math.round(v * 50f))
            }
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------ SMART Immersive 2.0 diagnostics

    private fun eventLabel(ordinal: Int): String =
        AtmosphereEventKind.entries.getOrNull(ordinal)?.label ?: ""

    private fun sphereLabel(ordinal: Int): String =
        com.sonicsphere.core.atmosphere.SpatialBloomKind.entries.getOrNull(ordinal)?.label ?: ""

    /** True when SMART runs and the user enabled the SMART Immersive ambience (UI helper/tests). */
    val smartImmersiveActive: Boolean
        get() = automation == "SMART" && smartConfig.atmosphereEnabled

    /** v0.23: honest snapshot of the Cinematic stage bus (plan vs really rendered). */
    private fun updateStageDiagnostics(plan: StagePlan?, nowMs: Long) {
        val t = engine.telemetry
        val played = engine.stageCuesPlayed()
        if (played > diagLastStageCuesPlayed) {
            diagLastStageCuesPlayed = played
            diagLastStageRenderedSound = StageSound.entries.getOrNull(engine.stageLastSoundKind())?.label ?: ""
            diagLastStageRenderedMovement = StageMovement.entries.getOrNull(engine.stageLastMovementKind())?.label ?: ""
            diagLastStageRenderedAtMs = nowMs
        }
        val busOn = engine.stageBusEnabled
        val voices = t.stageActiveVoices
        val bedPeak = t.stageBedPeak
        val recentlyRendered = nowMs - diagLastStageRenderedAtMs < 8_000L
        val busActive = busOn && (voices > 0 || bedPeak > 1e-5f || (recentlyRendered && nowMs - diagLastStageRenderedAtMs < 2_500L))
        val renderedSound = if (busOn && (voices > 0 || bedPeak > 1e-5f) || (busOn && recentlyRendered && engine.stageCuesPlayed() > 0L && nowMs - diagLastStageRenderedAtMs < 5_000L)) diagLastStageRenderedSound else ""
        val renderedMovement = if (renderedSound.isNotEmpty()) diagLastStageRenderedMovement else ""
        val sel = plan?.sound
        val mv = plan?.movement
        val restRemaining = if (plan != null && plan.rest) ((plan.restRemainingMs + 999) / 1000).toInt() else 0
        val sceneRemaining = if (plan != null && plan.sceneEndsAtMs > nowMs) ((plan.sceneEndsAtMs - nowMs + 999) / 1000).toInt() else 0
        val active = plan?.enabled == true && (!plan.noOp || plan.cues.isNotEmpty())
        atmosphereDiag = AtmosphereDiagnostics(
            selectedStyle = smartConfig.atmosphereStyle,
            appliedStyle = plan?.style,
            engineStyle = engine.stageBusStyle(),
            requestedActive = true,
            busEnabled = busOn,
            busActive = busActive,
            analysisSource = smartDecision?.atmospherePlan?.source ?: "",
            analysisConfidence = smartDecision?.atmospherePlan?.analysisConfidence ?: 0f,
            usesLocalFallback = smartDecision?.atmospherePlan?.usesLocalFallback ?: true,
            phase = if (plan?.rest == true) "repos" else if (plan?.noOp == true) "abstention" else "scene",
            section = smartDecision?.metrics?.let { "" } ?: "",
            noOp = plan?.noOp ?: true,
            appliedToAudio = active,
            justification = plan?.reason ?: "",
            detectedEvent = plan?.event?.label ?: "",
            selectedEvent = plan?.cues?.firstOrNull()?.let { it.sound.label } ?: sel?.label ?: "",
            renderedEvent = renderedSound,
            selectedTextures = listOfNotNull(sel?.label),
            renderedTextures = if (renderedSound.isNotEmpty()) listOf(renderedSound) else emptyList(),
            requestedLayerGains = plan?.cues?.joinToString(" · ") { it.sound.label + " " + "%.2f".format(it.gain) } ?: "",
            renderedLayerGains = if (renderedSound.isNotEmpty()) "$renderedSound · $renderedMovement · ${voices} voix" else "",
            bedRmsDb = if (t.stageBedRms > 1e-6f) 20f * kotlin.math.log10(t.stageBedRms) else -120f,
            bedPeak = t.stageBedPeak,
            musicPeak = t.stageMusicPeak,
            outputPeak = t.stageOutPeak,
            headroomDb = if (t.stageOutPeak > 1e-6f) -20f * kotlin.math.log10(t.stageOutPeak) else 0f,
            limiterActivityPct = if (t.stageBlocks > 0) (100f * t.stageLimiterBlocks / t.stageBlocks).coerceIn(0f, 100f) else 0f,
            limiterGrDb = t.stageLimiterGrDb,
            musicDuckDb = t.stageDuckDb,
            eventsPlayed = played,
            eventsCompleted = engine.stageCuesCompleted(),
            activeBlocks = t.stageBlocks,
            lastActivityAgeMs = if (t.stageLastBlockNanos > 0L) ((System.nanoTime() - t.stageLastBlockNanos) / 1_000_000L).coerceAtLeast(0L) else -1L,
            character = plan?.character ?: "",
            characterConfidence = 0f,
            characterReason = "",
            scene = plan?.scene ?: "",
            sceneRemainingSec = sceneRemaining,
            rest = plan?.rest ?: false,
            restRemainingSec = restRemaining,
            stageMode = "CINEMATIC (scène événementielle)", // overwritten below with the real style name
            stageDetectedEvent = plan?.event?.label ?: "",
            stageEventConfidence = plan?.eventConfidence ?: 0f,
            stageEventLatencyMs = plan?.eventLatencyMs ?: -1,
            stageEventReason = plan?.eventReason ?: "",
            stageScene = plan?.scene ?: "",
            stageSceneRemainingSec = sceneRemaining,
            stageRest = plan?.rest ?: false,
            stageRestRemainingSec = restRemaining,
            stageNoOp = plan?.noOp ?: true,
            stageReason = plan?.reason ?: "",
            stageSoundSelected = sel?.label ?: "",
            stageMovementSelected = mv?.label ?: "",
            stageSoundFamily = sel?.family?.label ?: "",
            stageSoundRendered = renderedSound,
            stageMovementRendered = renderedMovement,
            stageRenderedAgeMs = if (diagLastStageRenderedAtMs > 0L) (nowMs - diagLastStageRenderedAtMs).coerceAtLeast(0L) else -1L,
            stageBusEnabled = busOn,
            stageBusActive = busActive,
            stageBedRmsDb = if (t.stageBedRms > 1e-6f) 20f * kotlin.math.log10(t.stageBedRms) else -120f,
            stageBedPeak = t.stageBedPeak,
            stageMusicPeak = t.stageMusicPeak,
            stageDuckDb = t.stageDuckDb,
            stageActiveVoices = voices,
            stageCuesPlayed = played,
            stageCuesCompleted = engine.stageCuesCompleted(),
            stageCuesDropped = engine.stageCuesDropped(),
            stageCuesInWindow = plan?.cuesInWindow ?: 0,
            stageProfile = plan?.profile ?: "",
            stageProfileConfidence = plan?.profileConfidence ?: 0f,
            stageProfileReason = plan?.profileReason ?: "",
            stageContext = plan?.context ?: "",
            stageVoicePresent = plan?.voicePresent ?: false,
            stageBassHeavy = plan?.bassHeavy ?: false,
            stageSoundCompatibility = plan?.soundCompatibility ?: 0f,
            stageSoundReason = plan?.soundReason ?: "",
            stageRefusalReason = plan?.refusalReason ?: "",
            stageRefusalsTotal = smart.stageV024RefusedTotal(),
            stageSpatialGainRequested = if (plan != null && plan.spatialGainRequested > 0f) plan.spatialGainRequested else engine.stageSpatialGainRequested(),
            stageSpatialGainApplied = if (busOn) engine.stageSpatialGainApplied() else 0f,
            stageSpatialEnergyPct = if (busOn) engine.stageSpatialEnergyPct() else 0f,
            stagePanSwing = if (busOn) engine.stagePanSwing() else 0f,
            stageExcursion = if (busOn) engine.stageExcursion() else 0f,
            stageMaxIldDb = if (busOn) engine.stageMaxIldDb() else 0f,
            stageBalanceDb = if (busOn) engine.stageBalanceDb() else 0f,
            stageOutputLevelDb = if (t.stageOutPeak > 1e-6f) 20f * kotlin.math.log10(t.stageOutPeak) else -120f,
            stageSpatialEngine = plan?.spatialEngine ?: "",
        ).let { d ->
            d.copy(
                stageMode = when (smartConfig.atmosphereStyle) {
                    AtmosphereStyle.DREAMSCAPE -> "DREAMSCAPE (scène contextuelle v0.24)"
                    AtmosphereStyle.CINEMATIC -> "CINEMATIC (scène contextuelle v0.24)"
                    AtmosphereStyle.DIRECTOR -> "DIRECTOR (bus d'ambiance v0.22)"
                },
            )
        }
    }

    /**
     * v0.28: control-thread diagnostics of the three music-spatial identities. Nothing is added to
     * the music: the snapshot separates what was requested (raw), what was accepted (after
     * ceilings / guardian trim), what the audio thread really applied, and why it was reduced or
     * neutralised.
     */
    private fun updateV025Diagnostics(nowMs: Long, on: Boolean) {
        val d = smart.spatialDirectiveV040
        val st = smart.spatialTelemetryV040
        val stBase = st?.base ?: com.sonicsphere.core.stage.StageTelemetryV033()
        val rep = smart.spatialSystem40.director.guardian.lastReport
        val blocks = if (on && stBase != null) stBase.blocks else 0L
        val active = on && d.active
        val applied = active && !d.neutral && blocks > 0L
        val growing = blocks > diagLastV025Blocks
        diagLastV025Blocks = blocks
        val flags = when {
            d.guardianVeto -> "sortie hors plage avant limiteur : traitement neutre d'urgence (la queue de réverbération décroît)"
            d.guardianFlags != 0 -> listOfNotNull(
                if ((d.guardianFlags and 1) != 0) "largeur / corrélation (diagnostic)" else null,
                if ((d.guardianFlags and 8) != 0) "bande corps / voix (diagnostic)" else null,
                if ((d.guardianFlags and 16) != 0) "basses (diagnostic)" else null,
            ).joinToString(", ") + " · aucun trim spatial (v0.30)"
            d.trimFactor < 0.999f -> "faille technique réelle : scène réduite ×%.2f (plancher 0,70, jamais neutralisée hors urgence)".format(d.trimFactor)
            else -> ""
        }
        val v027Status = when {
            !active -> "inactif : aucune scène demandée (musique d'origine)"
            d.guardianVeto -> "NEUTRE D'URGENCE par le gardien (sortie hors plage avant limiteur)"
            d.neutral -> "NEUTRE (silence réel ou pause) : musique d'origine, queue de réverbération préservée"
            d.ceilingLimited || d.trimFactor < 0.999f -> "accepté après plafond / atténuation du gardien ×%.2f".format(d.trimFactor)
            else -> "accepté tel quel"
        }
        val requested = if (active) "orbite %.2f→%.2f · largeur %.2f→%.2f · air %.2f · azimut corps %+.2f→%+.2f (%s) · aigu %+.2f→%+.2f · air %+.2f · distance %.2f · élévation %+.2f · largeur Immersive %.2f · air %.2f · réflexions %.2f · réverb %.1f dB (%s) · basses %+.1f dB".format(
            d.rawOrbitMix, d.orbitMix, d.rawWideMix, d.wideMix, d.airMix, d.rawAzimuth, d.azimuth, if (d.protectVoice) "voix protégée : mobilité modérée" else "mobilité complète", d.rawAzimuthHigh, d.azimuthHigh, d.azimuthAir, d.distance, d.elevation, d.width, d.air, d.reflections, d.reverbDb, d.roomPolicy, d.bassTrimDb) else ""
        val rendered = if (blocks > 0L) "orbite %.2f · largeur %.2f · air %.2f · azimut corps %+.2f · aigu %+.2f · air %+.2f · distance %.2f · élévation %+.2f · largeur Immersive %.2f · air %.2f · réflexions %.2f · réverb %.1f dB · basses %+.1f dB · ITD %.0f µs (aigu %.0f µs, air %.0f µs)".format(
            stBase.appliedOrbitMix, stBase.appliedWideMix, stBase.appliedAirMix, stBase.appliedAzimuth, stBase.appliedAzimuthHigh, stBase.appliedAzimuthAir, stBase.appliedDistance, stBase.appliedElevation, stBase.appliedWidth, stBase.appliedAir, stBase.appliedReflections, stBase.appliedReverbDb, stBase.appliedBassDb, stBase.itdUs, stBase.itdHighUs, stBase.itdAirUs) else ""
        atmosphereDiag = AtmosphereDiagnostics(
            selectedStyle = smartConfig.atmosphereStyle,
            appliedStyle = if (active) d.style else null,
            engineStyle = if (active) d.style else null,
            requestedActive = on,
            busEnabled = active,
            busActive = applied && growing,
            analysisSource = if (on) "Directeur V0.40 conservé en V0.41 : Music Intelligence (sections/transitions/émotions/instruments probabilistes) + gestes centrés + accents ponctuels synchronisés + respiration + 3e couche air + Reverb Room pilotée + gardien technique + Spatial Score (${scoreStatus} ; suivi=${d.scoreSource}, sync=${d.scoreInSync})" else "SMART arrêté ou ambiance désactivée",
            analysisConfidence = d.momentConfidence,
            usesLocalFallback = true,
            phase = when {
                !on -> "arrêt"
                !active -> "analyse"
                d.neutral -> "neutre"
                else -> "traitement"
            },
            section = d.section.ifBlank { d.moment },
            noOp = !applied,
            appliedToAudio = applied,
            justification = d.reason,
            detectedEvent = if (d.event != com.sonicsphere.core.stage.StageEvent.NONE) d.event.label else "",
            selectedEvent = "",
            renderedEvent = if (applied) d.movement else "",
            renderedTextures = emptyList(),
            requestedLayerGains = requested,
            renderedLayerGains = rendered,
            activeBlocks = blocks,
            stageMode = "v0.41 (focus stéréo neutre, voix/basses, instrumentation) · v0.40 (CPU JIT corrigé + coordination voix/basses locale + équilibre adaptatif au mouvement + accents/respiration) · couches doublons retirées : ${v025StrippedLayers.ifBlank { "aucune" }}",
            v025Path = "MusicSpatialStageV041 (EngineCore) · noyau dry exact + suppression du contrepoids wet + side boost annulé sur pan >6 dB + compensateur unique de biais moteur gelé pendant les gestes + instrumentation par bus · basses 0 dB hors scène · aucun écrêtage interne, limiteur 0,97 en aval · aucun bus de sons ajoutés",
            v025Moment = d.moment,
            v025MomentConfidence = d.momentConfidence,
            v025Section = d.section,
            v025Movement = d.movement,
            v025DirectiveReason = d.reason,
            v025Active = active,
            v025Neutral = !active || d.neutral,
            v025GuardianVeto = d.guardianVeto,
            v025GuardianFlags = d.guardianFlags,
            v025GuardianReason = if (flags.isNotEmpty()) flags else rep.reason,
            v025GuardianChecks = d.guardianChecks,
            v025TruePeakDb = d.truePeakDb,
            v025FocusElement = d.focusElement.label,
            v025FocusLevel = d.focusLevel,
            v025FocusConfidence = d.focusConfidence,
            v025FocusReason = d.focusReason,
            v025BassReason = d.bassReason,
            v025BassHeavy = d.bassHeavy,
            v025WidthRequested = d.width,
            v025DepthRequested = d.distance,
            v025FocusRequested = d.azimuth,
            v025SphericalRequested = d.wideMix,
            v025ReverbRequested = d.reverbDb,
            v025BassRequestedDb = d.bassTrimDb,
            v025ProtectVoice = d.protectVoice,
            v025AppliedWidth = if (active && st != null) stBase.appliedWidth else 0f,
            v025AppliedDepth = if (active && st != null) stBase.appliedDistance else 0f,
            v025AppliedFocus = if (active && st != null) stBase.appliedAzimuth else 0f,
            v025AppliedSpherical = if (active && st != null) stBase.appliedWideMix else 0f,
            v025AppliedReverb = if (active && st != null) stBase.appliedReverbDb else 0f,
            v025AppliedBassDb = if (active && st != null) stBase.appliedBassDb else 0f,
            v025OutPeak = if (active && st != null) stBase.outPeak else 0f,
            v025InPeak = if (active && st != null) stBase.inPeak else 0f,
            v025SidePct = if (active && st != null) stBase.sidePct else 0f,
            v025Correlation = if (active && st != null) stBase.correlation else 1f,
            v025BalanceDb = if (active && st != null) stBase.balanceDb else 0f,
            v025DriftDb = if (active && st != null) stBase.driftDb else 0f,
            v025RmsDeltaDb = if (active && st != null) stBase.rmsDeltaDb else 0f,
            v025BassDeltaDb = if (active && st != null) stBase.bassBandDeltaDb else 0f,
            v025RestDeltaDb = if (active && st != null) stBase.bodyDeltaDb else 0f,
            v025Blocks = blocks,
            v025NeutralBlocks = if (on && st != null) stBase.neutralBlocks else 0L,
            v025TrimmedBlocks = if (on && st != null) stBase.peakOverUnityBlocks else 0L,
            v025GuardianReductions = if (on && st != null) stBase.peakOverUnityBlocks else 0L,
            v025PeakTrim = 1f,
            v025RmsGain = if (active && st != null) stBase.rmsGain else 1f,
            v027Engine = "SpatialUnit V0.38 (orbite corps/voix avec ITD voix 0,30 ms + aigu) + ImmersiveUnit (largeur/air/réflexions) + ReverbUnit (sans basses) · découpe 180 Hz / 1,4 kHz",
            v027OrbitRaw = d.rawOrbitMix,
            v027WideRaw = d.rawWideMix,
            v027OrbitRequested = d.orbitMix,
            v027WideRequested = d.wideMix,
            v027OrbitApplied = if (active && st != null) stBase.appliedOrbitMix else 0f,
            v027WideApplied = if (active && st != null) stBase.appliedWideMix else 0f,
            v027AzimuthHighRequested = d.azimuthHigh,
            v027AzimuthHighApplied = if (active && st != null) stBase.appliedAzimuthHigh else 0f,
            v027ElevationRequested = d.elevation,
            v027ElevationApplied = if (active && st != null) stBase.appliedElevation else 0f,
            v027AirRequested = d.air,
            v027AirApplied = if (active && st != null) stBase.appliedAir else 0f,
            v027ReflectionsRequested = d.reflections,
            v027ReflectionsApplied = if (active && st != null) stBase.appliedReflections else 0f,
            v027DryGainApplied = if (active && st != null) stBase.appliedDryGain else 1f,
            v027BassTrimApplied = if (active && st != null) stBase.appliedBassDb else 0f,
            v027ItdUs = if (active && st != null) stBase.itdUs else 0f,
            v027ItdHighUs = if (active && st != null) stBase.itdHighUs else 0f,
            v027BodyDeltaDb = if (active && st != null) stBase.bodyDeltaDb else 0f,
            v027TrimFactor = d.trimFactor,
            v027CeilingLimited = d.ceilingLimited,
            v027Status = v027Status,
        )
        @Suppress("UNUSED_VARIABLE") val t = nowMs
    }

    /** v0.20: builds a control-thread snapshot of what the audio thread really rendered. */
    private fun updateAtmosphereDiagnostics(plan: AtmospherePlanSummary?, nowMs: Long) {
        val t = engine.telemetry
        val blocks = t.atmoBlocks
        val limBlocks = t.atmoLimiterBlocks
        if (!diagLastEnabled) {
            // New activation: restart the limiter-activity window and event counter window.
            diagLastActiveBlocks = blocks
            diagLastLimiterBlocks = limBlocks
            diagLimiterPct = 0f
            diagLastEventsPlayed = engine.atmosphereEventsPlayed()
            diagLastRenderedEvent = ""
            diagLastRenderedEventAtMs = 0L
            diagLastSpherePlayed = engine.atmosphereSpheresPlayed()
            diagLastRenderedSphere = ""
            diagLastRenderedSphereAtMs = 0L
        }
        val dBlocks = (blocks - diagLastActiveBlocks).coerceAtLeast(0L)
        val dLim = (limBlocks - diagLastLimiterBlocks).coerceAtLeast(0L)
        if (dBlocks > 0L) {
            val instantPct = (100f * dLim / dBlocks).coerceIn(0f, 100f)
            diagLimiterPct = diagLimiterPct * 0.70f + instantPct * 0.30f
        }
        diagLastActiveBlocks = blocks
        diagLastLimiterBlocks = limBlocks

        val targetCount = engine.atmosphereCopyTargetMix(diagTargetMix)
        val smoothCount = engine.atmosphereCopySmoothMix(diagSmoothMix)
        val mask = t.atmoRenderedMask
        val selectedNames = ArrayList<String>(AtmosphereLibrary.SIZE)
        val renderedNames = ArrayList<String>(AtmosphereLibrary.SIZE)
        val reqGains = StringBuilder()
        val renGains = StringBuilder()
        for (i in 0 until AtmosphereLibrary.SIZE) {
            val tex = AtmosphereLibrary.textures[i]
            if (diagTargetMix[i] > 1e-4f) {
                selectedNames.add(tex.name)
                if (reqGains.isNotEmpty()) reqGains.append(" · ")
                reqGains.append(tex.name).append(' ').append("%.3f".format(diagTargetMix[i]))
            }
            if ((mask and (1 shl i)) != 0) {
                renderedNames.add(tex.name)
                if (renGains.isNotEmpty()) renGains.append(" · ")
                renGains.append(tex.name).append(' ').append("%.3f".format(maxOf(diagSmoothMix[i], diagTargetMix[i])))
            }
        }
        if (selectedNames.isEmpty() && plan != null) {
            for (tg in plan.targets) {
                AtmosphereLibrary.texture(tg.id)?.let { selectedNames.add(it.name) }
            }
        }
        val played = engine.atmosphereEventsPlayed()
        if (played > diagLastEventsPlayed) {
            diagLastEventsPlayed = played
            diagLastRenderedEvent = eventLabel(engine.atmosphereLastEventKind())
            diagLastRenderedEventAtMs = nowMs
        }
        val activeKind = engine.atmosphereActiveEventKind()
        val renderedEvent = when {
            activeKind >= 0 -> eventLabel(activeKind)
            diagLastRenderedEvent.isNotEmpty() && nowMs - diagLastRenderedEventAtMs < 4_000L -> diagLastRenderedEvent
            else -> ""
        }
        val selectedEvent = when {
            plan == null -> ""
            plan.eventKind >= 0 && (plan.eventPending || plan.events.isNotEmpty()) -> eventLabel(plan.eventKind)
            plan.events.isNotEmpty() -> plan.events.last().kind.label
            else -> ""
        }
        // v0.21 spherical propagation: what was requested vs what the audio thread really played.
        val spheresPlayed = engine.atmosphereSpheresPlayed()
        if (spheresPlayed > diagLastSpherePlayed) {
            diagLastSpherePlayed = spheresPlayed
            diagLastRenderedSphere = sphereLabel(engine.atmosphereLastSphereKind())
            diagLastRenderedSphereAtMs = nowMs
        }
        val activeSphere = engine.atmosphereActiveSphereKind()
        val renderedSphere = when {
            activeSphere >= 0 -> sphereLabel(activeSphere)
            diagLastRenderedSphere.isNotEmpty() && nowMs - diagLastRenderedSphereAtMs < 14_000L -> diagLastRenderedSphere
            else -> ""
        }
        val selectedSphere = if (plan != null && plan.appliedToAudio && plan.spherePending && plan.sphereKind >= 0) sphereLabel(plan.sphereKind) else ""
        val bedRms = t.atmoBedRms
        val outPeak = t.atmoOutPeak
        val ageMs = if (t.atmoLastBlockNanos > 0L) {
            ((System.nanoTime() - t.atmoLastBlockNanos) / 1_000_000L).coerceAtLeast(0L)
        } else -1L
        atmosphereDiag = AtmosphereDiagnostics(
            selectedStyle = smartConfig.atmosphereStyle,
            appliedStyle = plan?.style,
            engineStyle = engine.atmosphereStyle(),
            requestedActive = true,
            busEnabled = engine.atmosphereMixerEnabled,
            busActive = engine.atmosphereMixerEnabled && (mask != 0 || activeKind >= 0 || bedRms > 2e-4f),
            analysisSource = plan?.source ?: "",
            analysisConfidence = plan?.analysisConfidence ?: 0f,
            usesLocalFallback = plan?.usesLocalFallback ?: true,
            phase = plan?.phase ?: "",
            section = plan?.section ?: "",
            noOp = plan?.noOp ?: false,
            appliedToAudio = plan?.appliedToAudio ?: false,
            justification = plan?.justification ?: "",
            detectedEvent = smart.detectedAtmosphereEvent,
            selectedEvent = selectedEvent,
            renderedEvent = renderedEvent,
            selectedTextures = selectedNames,
            renderedTextures = renderedNames,
            requestedLayerGains = reqGains.toString(),
            renderedLayerGains = renGains.toString(),
            bedRmsDb = if (bedRms > 1e-6f) 20f * kotlin.math.log10(bedRms) else -120f,
            bedPeak = t.atmoBedPeak,
            musicPeak = t.atmoMusicPeak,
            outputPeak = outPeak,
            headroomDb = if (outPeak > 1e-6f) -20f * kotlin.math.log10(outPeak) else 0f,
            limiterActivityPct = diagLimiterPct.coerceIn(0f, 100f),
            limiterGrDb = t.atmoLimiterGrDb,
            musicDuckDb = t.atmoDuckDb,
            eventsPlayed = played,
            eventsCompleted = engine.atmosphereEventsCompleted(),
            activeBlocks = blocks,
            lastActivityAgeMs = ageMs,
            character = plan?.character?.label ?: "",
            characterConfidence = plan?.characterConfidence ?: 0f,
            characterReason = plan?.characterReason ?: "",
            scene = plan?.scene ?: "",
            sceneRemainingSec = if (plan != null && plan.sceneEndsAtMs > nowMs) ((plan.sceneEndsAtMs - nowMs + 999) / 1000).toInt() else 0,
            rest = plan?.rest ?: false,
            restRemainingSec = if (plan != null && plan.rest) ((plan.restRemainingMs + 999) / 1000).toInt() else 0,
            sphereSelected = selectedSphere,
            sphereRendered = renderedSphere,
            spheresPlayed = spheresPlayed,
            spheresCompleted = engine.atmosphereSpheresCompleted(),
        )
        diagLastEnabled = true
    }

    /** Snapshot when the SMART Immersive ambience is not being rendered (off / SMART stopped). */
    private fun resetAtmosphereDiagnostics(plan: AtmospherePlanSummary?) {
        val names = ArrayList<String>(AtmosphereLibrary.SIZE)
        if (plan != null) for (tg in plan.targets) AtmosphereLibrary.texture(tg.id)?.let { names.add(it.name) }
        atmosphereDiag = AtmosphereDiagnostics(
            selectedStyle = smartConfig.atmosphereStyle,
            appliedStyle = plan?.style,
            engineStyle = null,
            requestedActive = false,
            busEnabled = false,
            busActive = false,
            analysisSource = plan?.source ?: "",
            analysisConfidence = plan?.analysisConfidence ?: 0f,
            usesLocalFallback = plan?.usesLocalFallback ?: true,
            phase = plan?.phase ?: "",
            section = plan?.section ?: "",
            noOp = plan?.noOp ?: false,
            appliedToAudio = false,
            justification = plan?.justification ?: "",
            detectedEvent = smart.detectedAtmosphereEvent,
            selectedEvent = if (plan != null && plan.events.isNotEmpty()) plan.events.last().kind.label else "",
            renderedEvent = "",
            selectedTextures = names,
            renderedTextures = emptyList(),
            requestedLayerGains = "",
            renderedLayerGains = "",
            bedRmsDb = -120f,
            bedPeak = 0f,
            musicPeak = 0f,
            outputPeak = 0f,
            headroomDb = 0f,
            limiterActivityPct = 0f,
            limiterGrDb = 0f,
            musicDuckDb = 0f,
            eventsPlayed = engine.atmosphereEventsPlayed(),
            eventsCompleted = engine.atmosphereEventsCompleted(),
            activeBlocks = 0L,
            lastActivityAgeMs = -1L,
            character = plan?.character?.label ?: "",
            characterConfidence = plan?.characterConfidence ?: 0f,
            characterReason = plan?.characterReason ?: "",
            scene = plan?.scene ?: "",
            sceneRemainingSec = 0,
            rest = plan?.rest ?: false,
            restRemainingSec = if (plan != null && plan.rest) ((plan.restRemainingMs + 999) / 1000).toInt() else 0,
            sphereSelected = "",
            sphereRendered = "",
            spheresPlayed = engine.atmosphereSpheresPlayed(),
            spheresCompleted = engine.atmosphereSpheresCompleted(),
        )
        diagLastEnabled = false
        diagLastSpherePlayed = 0L
        diagLastRenderedSphere = ""
        diagLastRenderedSphereAtMs = 0L
        diagLastActiveBlocks = 0L
        diagLastLimiterBlocks = 0L
        diagLimiterPct = 0f
        diagLastRenderedEvent = ""
        diagLastRenderedEventAtMs = 0L
    }

    // ------------------------------------------------------------------ main tick (control thread)
    private fun tick() {
        syncHeadSensorLocked()
        val now = nowMs()
        val route = effectiveRoute()
        var displayName = Modes.spec(activeMode).name
        var stateBypass = bypass
        val musicSnap = music.snapshot
        // v0.19: a real track change clears the direction state (no leftover layer from the old song).
        if (musicSnap.trackId != lastSmartTrackId) {
            val previousTrack = lastSmartTrackId
            lastSmartTrackId = musicSnap.trackId
            if (previousTrack != null && automation == "SMART") {
                smart.resetAtmosphereDirection()
                smart.clearSpatialScoreV035()
            }
            if (previousTrack != null) smart.seekResetV035()
            scorePendingV035 = null; timelinePendingV035 = null; scorePendingKey = null; scoreAppliedKey = null
            scoreDoneV035 = false; scoreProgressV035 = 0f; scoreEventsV035 = 0
            // v0.35: a track change never reuses buffered future samples of the previous track.
            engine.flushLookaheadV035(); lookaheadFlushPendingV035 = true; lookaheadRearmPendingV035 = true
            lastLookaheadPosMs = -1L; lastLookaheadPosAtMs = 0L; lookaheadFallbackActiveV035 = false
            if (musicSnap.trackId != null && automation == "SMART") scheduleScorePreanalysis(musicSnap.trackId)
            else if (musicSnap.trackId == null) scoreStatus = "source externe / aucune piste locale : prelecture circulaire (lookahead) + analyse temps reel"
        }
        // v0.35: seek detection on local playback (position jump) -> flush lookahead + stale cues.
        val posForLa = musicSnap.positionMs
        // v0.36: detect short seeks too (< 2.5 s) by comparing the position delta with the
        // elapsed wall time while playing; a real jump > 450 ms flushes stale lookahead/cues.
        if (posForLa >= 0L) {
            val prevPos = lastLookaheadPosMs; val prevAt = lastLookaheadPosAtMs
            if (prevPos >= 0L && prevAt > 0L) {
                val dt = (now - prevAt).coerceIn(0L, 5000L)
                val expected = if (musicSnap.playing) dt else 0L
                if (kotlin.math.abs((posForLa - prevPos) - expected) > 450L) {
                    engine.flushLookaheadV035(); lookaheadRearmPendingV035 = true
                    smart.seekResetV035()
                }
            }
            lastLookaheadPosMs = posForLa; lastLookaheadPosAtMs = now
        } else { lastLookaheadPosMs = -1L; lastLookaheadPosAtMs = 0L }
        val pendingScore = scorePendingV035
        if (pendingScore != null && scorePendingKey == musicSnap.trackId) {
            scorePendingV035 = null
            val tl = timelinePendingV035; timelinePendingV035 = null
            smart.loadSpatialScoreV035(pendingScore, musicSnap.trackId)
            smart.loadTimelineV035(tl, musicSnap.trackId)
            scoreAppliedKey = musicSnap.trackId
            scoreDoneV035 = true
        }
        syncLoudnessTrackLocked(musicSnap, now)
        val anyPlaying = playing || musicSnap.playing

        // Auto EQ: finish the measurement window started by runAutoEq().
        if (autoEqPending) {
            if (!anyPlaying) {
                autoEqPending = false
                autoEqReport = "Auto EQ annulé : la lecture est arrêtée."
                message = autoEqReport
            } else if (now >= autoEqDeadlineMs) {
                autoEqPending = false
                finishAutoEq()
            }
        }

        when (automation) {
            "MIX" -> {
                val frame = mix.frame(now)
                lastMixFrame = frame
                persistMixRuntimeIfChanged(frame)
                // Quick layers and the A/B bypass stay effective while MIX drives the scenes.
                val plan = AutomationStack.mixPlan(frame.layers, frame.sceneName, bypass, quickBassDb, quickClarity, quickSpace)
                // The base spatial mode does not drive the sound while MIX runs: it is not part of
                // the signature, so selecting 3D/4D/8D/16D/360 never recompiles or restarts the engine.
                val sig = layersSignature("MIX", plan.engineLayers, plan.bypass)
                if (sig != lastMixSig) {
                    lastMixSig = sig
                    engine.setParams(compileParams(plan.engineLayers, plan.bypass, plan.label))
                }
                effectiveLayers = plan.layers
                stateBypass = plan.bypass
                displayName = plan.label
                updateConflictsIfNeeded(plan.layers)
            }
            "SMART" -> {
                val decision = smart.tick(now, if (musicSnap.trackId != null) musicSnap.positionMs else -1L, musicSnap.playing)
                // v0.35 true lookahead: ONLY for external sources (no local track = captured stream).
                // Local files use the pre-analysed timeline (MP3/M4A/WAV) with no added latency.
                // Captured samples only; the audio thread never allocates, reads files or touches the network.
                val externalSource = musicSnap.trackId == null && anyPlaying
                val desired = if (externalSource) lookaheadProfileSettingV035 else com.sonicsphere.core.stage.LookaheadProfileV035.OFF
                if (desired != lookaheadDesiredV035) {
                    lookaheadDesiredV035 = desired
                    engine.setLookaheadV035(desired)
                    lookaheadRearmPendingV035 = desired != com.sonicsphere.core.stage.LookaheadProfileV035.OFF
                    lookaheadFallbackActiveV035 = false; lookaheadLastUnderrunsV035 = 0L
                    lookaheadAutoV035.reset()
                    lastLookaheadRouteV035 = route.name
                }
                if (route.name != lastLookaheadRouteV035) {
                    // Device / route change: buffered samples belong to the previous route.
                    lastLookaheadRouteV035 = route.name
                    if (externalSource) { engine.flushLookaheadV035(); engine.lookaheadRearmV035(); smart.seekResetV035() }
                }
                if (lookaheadRearmPendingV035 && desired != com.sonicsphere.core.stage.LookaheadProfileV035.OFF) {
                    lookaheadRearmPendingV035 = false
                    if (!lookaheadFlushPendingV035) engine.lookaheadRearmV035()
                }
                if (lookaheadFlushPendingV035) lookaheadFlushPendingV035 = false
                val laStats = engine.lookaheadStatsV035()
                // Automatic real-time fallback / re-arm (pure policy LookaheadAutoFallbackV035, JVM-tested).
                val laAction = lookaheadAutoV035.update(now, externalSource, desired.delayMs, anyPlaying, laStats, SAMPLE_RATE)
                when (laAction) {
                    com.sonicsphere.core.stage.LookaheadAutoFallbackV036.Action.FALLBACK -> {
                        // Captured audio passes through untouched until re-arm: no audio cut.
                        engine.lookaheadFallbackV035()
                        smart.seekResetV035()
                    }
                    com.sonicsphere.core.stage.LookaheadAutoFallbackV036.Action.REARM -> {
                        // Cooldown elapsed while playing: flush, re-arm, warm up again.
                        engine.flushLookaheadV035(); engine.lookaheadRearmV035()
                        lookaheadRearmPendingV035 = false
                        smart.seekResetV035()
                    }
                    com.sonicsphere.core.stage.LookaheadAutoFallbackV036.Action.NONE -> {}
                }
                lookaheadFallbackActiveV035 = lookaheadAutoV035.fallbackActive
                lookaheadLastUnderrunsV035 = laStats.underrunBlocks
                smart.lookaheadStreamV035 = if (externalSource && desired != com.sonicsphere.core.stage.LookaheadProfileV035.OFF && !lookaheadFallbackActiveV035) engine.lookaheadCueV035() else null
                smart.lookaheadStreamV040 = smart.lookaheadStreamV035
                val profileSpec = Modes.spec(decision.profile)
                val art = decision.artistic
                // v0.9 personalities:
                //  - SMART Immersive = continuous artistic director: the layers built by ArtisticDirector
                //    are rendered directly (no preset profile stack);
                //  - SMART Balanced = discreet profile-based plan (preserved v0.8 behaviour).
                val immersive = smartConfig.personality == SmartPersonality.IMMERSIVE
                val plan: AutomationStack.Plan
                val sig: String
                if (immersive) {
                    val label = if (art.atmosphere != Atmosphere.UNKNOWN) "SMART Immersive · ${art.atmosphere.label}" else "SMART Immersive"
                    plan = AutomationStack.artisticPlan(
                        art.layers, label, decision.freezeMotion || art.silent, bypass,
                        quickBassDb, quickClarity, quickSpace, decision.intensity, masterIntensity,
                    )
                    sig = "ART|${art.atmosphere}|${art.active}|${art.held}|${art.silent}|${art.voiceAnchor}|${decision.freezeMotion}|${decision.clippingWarning}|$masterGainDb|$route|lm=${musicSnap.loudnessMatch}|${artisticSignature(label, plan.layers, plan.bypass)}"
                } else {
                    val base = if (decision.profile == ModeId.CUSTOM) customLayers else Modes.adaptForRoute(profileSpec, route)
                    // Quick layers and the A/B bypass stay effective while SMART adapts the profile.
                    plan = AutomationStack.smartPlan(
                        base, profileSpec.name, decision.freezeMotion, bypass,
                        quickBassDb, quickClarity, quickSpace, decision.intensity, masterIntensity,
                        decision.environmentDepth, decision.environmentWidth, decision.environmentDiffusion,
                        decision.environmentAmbience,
                    )
                    sig = "${decision.profile}|${(decision.intensity * 100).toInt()}|${(decision.environmentDepth * 50).toInt()}|${(decision.environmentWidth * 50).toInt()}|${(decision.environmentDiffusion * 50).toInt()}|${(decision.environmentAmbience * 50).toInt()}|${decision.freezeMotion}|${decision.clippingWarning}|$masterIntensity|$masterGainDb|$route|lm=${musicSnap.loudnessMatch}|${layersSignature(decision.profile.name, plan.layers, plan.bypass)}"
                }
                if (sig != lastSmartSig) {
                    lastSmartSig = sig
                    // Decision intensity scales every layer (quick layers included) in engineLayers.
                    // v0.25: the music spatial stage owns width / depth / focus / bass / dynamics, so the
                    // layers that would duplicate it are removed from the engine plan (tonal, voice, quick kept).
                    val engineLayers = if (legacyAddedSoundBuses) plan.engineLayers else AutomationStack.stripForV025(plan.engineLayers)
                    v025StrippedLayers = AutomationStack.strippedTypesForV025(plan.engineLayers).joinToString(" · ")
                    engine.setParams(compileParams(engineLayers, plan.bypass, plan.label))
                }
                effectiveLayers = plan.layers
                stateBypass = plan.bypass
                displayName = plan.label
                updateConflictsIfNeeded(plan.layers)
                smartDecision = decision
            }
            else -> {
                val layers = if (activeMode == ModeId.ORIGINAL) emptyList() else withQuickLayers(staticLayersFor(activeMode, route))
                val sig = layersSignature(activeMode.name, layers, bypass)
                if (sig != lastStaticSig) {
                    lastStaticSig = sig
                    val params = if (activeMode == ModeId.ORIGINAL) {
                        EngineParams(bypass = true, masterGainDb = masterGainDb, masterIntensity = 1f, sourceLabel = Modes.spec(ModeId.ORIGINAL).name, abLoudnessMatch = music.snapshot.loudnessMatch)
                    } else compileParams(layers, bypass, activeProfileName ?: Modes.spec(activeMode).name)
                    engine.setParams(params)
                }
                effectiveLayers = layers
                stateBypass = bypass || activeMode == ModeId.ORIGINAL
                displayName = activeProfileName ?: Modes.spec(activeMode).name
                updateConflictsIfNeeded(layers)
            }
        }

        // v0.17: Artistic Atmosphere bus — only when SMART runs AND the user enabled it.
        // v0.23: DIRECTOR keeps this unchanged reference path. CINEMATIC and DREAMSCAPE now use
        // the event-driven Cinematic stage bus (real sound library + SpatialUnit + ReverbUnit):
        // the legacy noise-bed mixer is stopped in these two styles so no continuous hiss plays.
        val atmoOn = automation == "SMART" && smartConfig.atmosphereEnabled
        val atmoPlan = smartDecision?.atmospherePlan
        val stagePlan = smart.stagePlan
        if (atmoOn && !legacyAddedSoundBuses) {
            // v0.25: SMART Immersive - DIRECTOR / CINEMATIC / DREAMSCAPE. The three identities process
            // the MUSIC ITSELF through EngineCore.setMusicSpatial: no noise bed, no cue, no sound from
            // the 59-sound library. Any legacy added-sound bus still on is stopped immediately.
            if (lastAtmoPushed) {
                engine.setAtmosphere(false, null)
                engine.telemetry.atmoRenderedMask = 0
                engine.telemetry.atmoBedRms = 0f; engine.telemetry.atmoBedPeak = 0f
                engine.telemetry.atmoDuckDb = 0f; engine.telemetry.atmoLimiterGrDb = 0f
            }
            if (lastStagePushed) {
                engine.setStage(false)
                stageCueQueue.clear()
                stageQueueStyle = null
                lastStagePushed = false
            }
            lastAtmoPushed = false
            // Directive computed by the last smart.tick() -> audio thread, then refresh the telemetry
            // snapshot that the next tick will read (control thread only).
            engine.setMusicSpatialV031(smart.spatialDirectiveV031)
            smart.spatialTelemetryV031 = engine.musicSpatialTelemetryV031()
            engine.setMusicSpatialV033(smart.spatialDirectiveV033)
            smart.spatialTelemetryV033 = engine.musicSpatialTelemetryV033()
            engine.setMusicSpatialV042(smart.spatialDirectiveV040)
            smart.spatialTelemetryV040 = engine.musicSpatialTelemetryV042()
            smart.spatialTelemetryV034 = null
            engine.setMusicSpatialV029(null)
            updateV025Diagnostics(now, true)
        } else if (atmoOn) {
        // ---- legacy added-sound paths (v0.20-v0.24), kept for the published contracts and benches, never executed.
        val stageOn = smartConfig.atmosphereStyle != AtmosphereStyle.DIRECTOR
        if (stageOn) {
            if (lastAtmoPushed) {
                engine.setAtmosphere(false, null)
                engine.telemetry.atmoRenderedMask = 0
                engine.telemetry.atmoBedRms = 0f; engine.telemetry.atmoBedPeak = 0f
                engine.telemetry.atmoDuckDb = 0f; engine.telemetry.atmoLimiterGrDb = 0f
            }
            engine.setStage(true, smartConfig.atmosphereStyle)
            if (stageQueueStyle != smartConfig.atmosphereStyle) {
                stageCueQueue.clear()
                stageQueueStyle = smartConfig.atmosphereStyle
            }
            if (stagePlan != null) {
                for (c in stagePlan.cues) if (stageCueQueue.size < 32) stageCueQueue.add(c)
            }
            while (stageCueQueue.isNotEmpty() && stageCueQueue.peek().atMs <= now) {
                val c = stageCueQueue.poll()
                val phase = ((c.seed.toLong() * 2654435761L) and 0xFFFFL).toFloat() / 65536f
                engine.triggerStageCue(c.sound.ordinal, c.movement.ordinal, c.gain, phase, c.seed, c.spatialGain)
            }
            while (stageCueQueue.isNotEmpty() && now - stageCueQueue.peek().atMs > 2_500L) stageCueQueue.poll()
            updateStageDiagnostics(stagePlan, now)
            lastAtmoPushed = false
            lastStagePushed = true
        } else {
            if (lastStagePushed) {
                engine.setStage(false)
                stageCueQueue.clear()
                stageQueueStyle = null
                lastStagePushed = false
            }
            if (atmoOn) {
                engine.setAtmosphere(true, smart.atmosphereLevels(), atmoPlan?.maxBedLevel ?: 0f, smartConfig.atmosphereStyle)
                if (atmoPlan != null && atmoPlan.appliedToAudio && atmoPlan.eventPending) {
                    if (atmoPlan.eventKind >= 0) engine.triggerAtmosphereEvent(atmoPlan.eventKind, atmoPlan.eventIntensity)
                    else engine.triggerAtmosphereEvent()
                }
                // v0.21: spherical propagation bloom decided by the scene director (bounded, synced).
                if (atmoPlan != null && atmoPlan.appliedToAudio && atmoPlan.spherePending && atmoPlan.sphereKind >= 0) {
                    engine.triggerAtmosphereSphere(atmoPlan.sphereKind, atmoPlan.sphereIntensity)
                }
                updateAtmosphereDiagnostics(atmoPlan, now)
                lastAtmoPushed = true
            } else {
                if (lastAtmoPushed) {
                    engine.setAtmosphere(false, null)
                    // Stop right now on the control thread side too: the next engine block is silent.
                    engine.telemetry.atmoRenderedMask = 0
                    engine.telemetry.atmoBedRms = 0f; engine.telemetry.atmoBedPeak = 0f
                    engine.telemetry.atmoDuckDb = 0f; engine.telemetry.atmoLimiterGrDb = 0f
                }
                resetAtmosphereDiagnostics(atmoPlan)
                lastAtmoPushed = false
            }
        }
        } else {
            // v0.25: not active (SMART stopped or SMART Immersive disabled) -> exact original music, no stage.
            if (lastStagePushed) {
                engine.setStage(false)
                stageCueQueue.clear()
                stageQueueStyle = null
                lastStagePushed = false
            }
            engine.setMusicSpatialV026(null)
            engine.setMusicSpatialV028(null)
            engine.setMusicSpatialV031(null)
            engine.setMusicSpatialV033(null)
            engine.setMusicSpatialV036(null)
            engine.setMusicSpatialV042(null)
            engine.setMusicSpatial(null)
            smart.lookaheadStreamV035 = null
            smart.lookaheadStreamV040 = null
            smart.spatialTelemetryV035 = null
            smart.spatialTelemetryV040 = null
            smart.spatialTelemetryV026 = null
            smart.spatialTelemetryV028 = null
            smart.spatialTelemetryV031 = null
            smart.spatialTelemetryV033 = null
            if (lastAtmoPushed) {
                engine.setAtmosphere(false, null)
                // Stop right now on the control thread side too: the next engine block is silent.
                engine.telemetry.atmoRenderedMask = 0
                engine.telemetry.atmoBedRms = 0f; engine.telemetry.atmoBedPeak = 0f
                engine.telemetry.atmoDuckDb = 0f; engine.telemetry.atmoLimiterGrDb = 0f
            }
            resetAtmosphereDiagnostics(atmoPlan)
            lastAtmoPushed = false
            updateV025Diagnostics(now, false)
        }

        // Real onset pulse (all modes) and tempo, from the always-on streaming analyzer.
        val analyzed = smart.analyzer.current()
        if (anyPlaying && analyzed.transient && analyzed.tempoConfidence > 0.35f) beatPulse = 1f
        beatPulse = (beatPulse * 0.82f).coerceIn(0f, 1f)
        if (!anyPlaying) beatPulse = 0f
        engine.beatPulse = beatPulse

        // Publish UI state (20 Hz, or 5 Hz in energy saving mode).
        val emitInterval = if (energyMode) 200L else 50L
        if (now - lastStateEmitMs >= emitInterval || now - lastStateEmitMs < 0) {
            lastStateEmitMs = now
            publishState(displayName, stateBypass, route)
        }

        // Keep the foreground notification up to date (throttled).
        if (playing && serviceRunning && now - lastServiceUpdateMs > 1000L) {
            lastServiceUpdateMs = now
            AudioService.updateNotificationIfRunning(appContext, displayName, stateBypass, playing)
        }
        // Widgets refresh on significant state changes; the provider also applies its own rate limit.
        maybeRefreshWidgets(displayName, stateBypass)
    }

    /**
     * Persists the stable MIX position (target scene when a crossfade is in progress), pause and
     * lock flags. Called from the control thread only and writes only on an actual change.
     */
    private fun persistMixRuntimeIfChanged(frame: MixFrame) {
        val scenes = mixConfig.scenes
        val stableIndex = if (frame.inTransition) {
            val idx = scenes.indexOfFirst { it.name == frame.nextSceneName }
            if (idx >= 0) idx else frame.sceneIndex
        } else frame.sceneIndex
        if (stableIndex != lastPersistedMixScene || frame.paused != lastPersistedMixPaused || frame.locked != lastPersistedMixLocked) {
            lastPersistedMixScene = stableIndex
            lastPersistedMixPaused = frame.paused
            lastPersistedMixLocked = frame.locked
            automationState = automationState.copy(mixSceneIndex = stableIndex, mixPaused = frame.paused, mixLocked = frame.locked)
            prefs.edit().putString("automation_state", ProfileCodec.encodeAutomationState(automationState)).apply()
        }
    }

    private var lastWidgetKey: String = ""

    private fun maybeRefreshWidgets(displayName: String, stateBypass: Boolean) {
        val key = "$displayName|$stateBypass|$playing|$automation|${sourceKind.name}|${captureStatus.name}|$activeMode|${(masterIntensity * 10).toInt()}|music:${music.snapshot.title}|${music.snapshot.playing}"
        if (key != lastWidgetKey) {
            lastWidgetKey = key
            SonicWidgetRefresh.request(appContext)
        }
    }

    private fun publishState(displayName: String, stateBypass: Boolean, route: OutputRoute) {
        val t = engine.telemetry
        val blockSeconds = BLOCK_FRAMES.toFloat() / SAMPLE_RATE
        val cpu = if (t.avgBlockNanos > 0f) (t.avgBlockNanos / (blockSeconds * 1_000_000_000f) * 100f).coerceIn(0f, 400f) else 0f
        val layers = effectiveLayers
        val mixFrameInfo = if (automation == "MIX") lastMixFrame else null
        val output = OutputInfo(
            route = route,
            label = if (outputOverride != null) "${route.label} (forcée)" else currentRouteLabel,
            detectedRoute = currentRoute,
            detectedLabel = currentRouteLabel,
            override = outputOverride,
            bufferFrames = trackBufferFrames,
            estimatedLatencyMs = trackLatencyMs,
            lowLatencyRequested = preferLowLatency,
            lowLatencyGranted = trackLowLatencyGranted,
        )
        val ms = music.snapshot
        val anyPlaying = playing || ms.playing
        val analyzedNow = smart.analyzer.current()
        val tempoOk = anyPlaying && analyzedNow.tempoConfidence >= 0.6f && analyzedNow.tempoBpm >= 40f
        _state.value = HubState(
            serviceRunning = serviceRunning,
            playing = anyPlaying,
            sourceKind = sourceKind,
            bypass = stateBypass,
            activeMode = activeMode,
            activeModeName = displayName,
            automation = automation,
            masterIntensity = masterIntensity,
            masterGainDb = masterGainDb,
            layers = layers,
            conflicts = conflicts,
            customLayers = customLayers,
            mixScene = mixFrameInfo?.sceneName ?: "",
            mixNextScene = mixFrameInfo?.let { it.nextSceneName ?: "" } ?: "",
            mixInTransition = mixFrameInfo?.inTransition ?: false,
            mixProgress = mixFrameInfo?.transitionProgress ?: 0f,
            mixPaused = mixFrameInfo?.paused ?: false,
            mixLocked = mixFrameInfo?.locked ?: false,
            smartLocked = smartConfig.locked,
            smartDecision = smartDecision,
            musicAi = smart.musicAi.snapshot(nowMs()),
            levels = Levels(t.outPeak, t.outRms, t.limiterGrDb, t.compressorGrDb, t.correlation),
            output = output,
            cpuPercent = cpu,
            avgBlockMs = t.avgBlockNanos / 1_000_000f,
            captureStatus = captureStatus,
            captureMessage = captureMessage,
            testToneHz = testToneHz,
            wavName = wavName,
            energyMode = energyMode,
            overlayEnabled = overlayEnabled,
            overlayStarting = overlayStarting,
            overlayPermitted = runCatching { Settings.canDrawOverlays(appContext) }.getOrDefault(false),
            activeProfileId = activeProfileId,
            activeProfileName = activeProfileName,
            mixConfig = mixConfig,
            smartConfig = smartConfig,
            atmosphereDiag = atmosphereDiag,
            autoEqReport = autoEqReport,
            autoEqPending = autoEqPending,
            headEnabled = headEnabled,
            headMethod = headMethod,
            headEffectiveMethod = HeadTracking.effectiveMethod(HeadTrackingConfig(headEnabled, headMethod, headSensitivity), headSensorDetail),
            headSensitivity = headSensitivity,
            headYawDeg = headYawDeg,
            headPitchDeg = headPitchDeg,
            headSensorAvailable = headSensorDetail != null,
            headSensorDetail = headSensorDetail,
            accentKey = accentKey,
            defaultVisualizer = defaultVisualizer,
            visualMode = visualMode,
            tutorialSeen = tutorialSeen,
            abStoredA = abA != null,
            abStoredB = abB != null,
            abActiveSlot = abActiveSlot,
            studio = studio,
            message = message,
            beat = beatPulse,
            tempoBpm = if (tempoOk) analyzedNow.tempoBpm else 0f,
            tempoConfidence = if (tempoOk) analyzedNow.tempoConfidence else 0f,
            quickBassDb = quickBassDb,
            quickClarity = quickClarity,
            quickSpace = quickSpace,
            uiLang = uiLang,
            uiTheme = uiTheme,
            rhythmSync = rhythmSync,
            btDetect = btDetect,
            studioWidener = studioWidener,
            studioWarmth = studioWarmth,
            musicAvailable = ms.connected,
            musicActive = ms.trackId != null,
            musicPlaying = ms.playing,
            musicBuffering = ms.buffering,
            musicPreparing = ms.playWhenReady && !ms.playing && !ms.ended,
            musicTrackId = ms.trackId,
            musicTitle = ms.title,
            musicArtist = ms.artist,
            musicAlbum = ms.album,
            musicArtworkPath = ms.artworkPath,
            musicPositionMs = ms.positionMs,
            musicDurationMs = ms.durationMs,
            musicIndex = ms.index,
            musicQueueSize = ms.queueSize,
            musicQueueIds = ms.queueIds,
            musicQueueRevision = ms.queueRevision,
            musicRepeat = ms.repeat.key,
            musicShuffle = ms.shuffle,
            musicError = ms.error,
            musicImporting = ms.importBusy,
            musicImportMessage = ms.importMessage,
            musicFormat = ms.formatLabel,
            musicInputRate = ms.inputRate,
            musicInputChannels = ms.inputChannels,
            musicBypassRate = ms.inputRate == 0 || ms.inputRate == SAMPLE_RATE,
            libraryCount = music.library.size,
            library = music.library.tracks,
            libraryRevision = ms.libraryRevision,
            musicSort = ms.sort.key,
            abLoudnessMatch = ms.loudnessMatch,
            musicPreferred = ms.musicPreferred,
            volumePercent = volumePercent,
            volumeMuted = volumeMuted,
            volumeGainDb = t.volumeGainDb,
            volumeClipping = t.volumeGainDb > 1f && t.limiterGrDb > 0.1f,
            normMode = loudnessSettings.mode.key,
            normEnabled = loudnessSettings.mode != LoudnessMode.OFF,
            normTargetLufs = loudnessSettings.targetLufs,
            normIntensity = loudnessSettings.intensity,
            normTransitionMs = loudnessSettings.transitionMs,
            normPeakProtection = loudnessSettings.peakProtection,
            normMaxBoostDb = loudnessSettings.maxBoostDb,
            normMaxCutDb = loudnessSettings.maxCutDb,
            normGainDb = t.loudnessGainDb,
            normMeasuredLufs = t.measuredLufs,
            normMeasuredPeakDb = t.measuredPeakDb,
            normSource = t.normalizationSource,
            limiterGrDb = t.limiterGrDb,
            bypassThroughLimiter = t.bypassThroughLimiter,
        )
    }

    /**
     * Feeds the loudness normaliser with the per-track seed (ReplayGain/R128 tags first, then a
     * cached measurement) when the music track changes, and stores progressive measurements in a
     * local cache. Called from the control thread only; never allocates on the audio thread.
     */
    private fun syncLoudnessTrackLocked(ms: com.sonicsphere.music.MusicSnapshot, now: Long) {
        val id = ms.trackId
        if (id != lastLoudnessTrackId) {
            lastLoudnessTrackId = id
            var lufs = Float.NaN
            var peak = 0f
            var source = ""
            if (id != null) {
                val track = music.library.track(id)
                val tagged = track?.taggedLufs
                if (tagged != null) {
                    lufs = tagged
                    peak = track.replayGainPeak ?: 0f
                    source = "metadata"
                } else {
                    val cached = loudnessPrefs.getFloat("lufs_$id", Float.NaN)
                    if (cached.isFinite() && cached in -60f..0f) {
                        lufs = cached
                        peak = loudnessPrefs.getFloat("peak_$id", 0f)
                        source = "cache"
                    }
                }
            }
            engine.setTrackSeed(lufs, peak, source)
            lastCacheSaveMs = 0L
        }
        if (id != null && now - lastCacheSaveMs > 10_000L) {
            val t = engine.telemetry
            val l = t.measuredLufs
            if (t.loudnessBlocks >= 5L && l.isFinite() && l in -60f..0f) {
                val old = loudnessPrefs.getFloat("lufs_$id", Float.NaN)
                if (!old.isFinite() || kotlin.math.abs(old - l) >= 0.2f) {
                    lastCacheSaveMs = now
                    val peak = if (t.measuredPeakDb > -100f) Math.pow(10.0, t.measuredPeakDb / 20.0).toFloat() else 0f
                    loudnessPrefs.edit().putFloat("lufs_$id", l).putFloat("peak_$id", peak).apply()
                }
            }
        }
    }

    // ------------------------------------------------------------------ playback control

    /** Starts the foreground service (needed before playback or capture). Returns false when Android refuses it. */
    private fun ensureService(): Boolean {
        if (serviceRunning) return true
        val intent = Intent(appContext, AudioService::class.java).setAction(AudioService.ACTION_START)
        return try {
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "foreground service start refused", t)
            message = "Android a refusé le démarrage du service en arrière-plan. Ouvrez l'application et relancez la lecture."
            false
        }
    }

    // ------------------------------------------------------------------ v0.5 music player routing

    /** Called from the main thread by MusicController when library/player state changed. */
    private fun onMusicChanged() {
        post { lastStaticSig = ""; lastSmartSig = ""; tick() }
    }

    /** Routes the main Play control to the last source the user chose: local music, demo source otherwise. */
    fun play() = post { requestPlay() }

    fun pausePlayback() = post { pauseEverything() }

    fun togglePlay() = post { if (playing || music.snapshot.isActive) pauseEverything() else requestPlay() }

    private fun requestPlay() {
        // musicPreferred is set when a local track starts (and cleared by the demo generator), so the
        // main Play button always resumes the source the user was listening to. A loaded library
        // alone does not hijack playback from the internal demo generator.
        if (music.snapshot.musicPreferred) startMusicPlayback() else startPlayback()
    }

    private fun pauseEverything() {
        val ms = music.snapshot
        if (ms.playing || ms.playWhenReady || ms.buffering) music.pause()
        stopPlayback()
        tick()
    }

    /** Stops the legacy audio thread/service so only the music player touches EngineCore/AudioTrack. */
    private fun stopLegacyForMusic() {
        if (playing) {
            playing = false
            stopPlaybackThread()
            abandonAudioFocus()
        }
        if (serviceRunning && capture == null) {
            try { appContext.stopService(Intent(appContext, AudioService::class.java)) } catch (_: Throwable) {}
        }
    }

    /** Control thread: makes the music player the active output and refreshes the DSP plan. */
    private fun startMusicPlayback() {
        stopLegacyForMusic()
        music.setMusicPreferred(true)
        lastStaticSig = ""
        lastSmartSig = ""
        tick()
        music.play()
        tick()
    }

    /** Bridge / mini-player: play or pause the local music player (leaving the legacy demo alone otherwise). */
    fun musicPlayPause() = post {
        val ms = music.snapshot
        if (ms.isActive) {
            music.pause()
        } else {
            startMusicPlayback()
        }
        tick()
    }

    fun musicNext() = post { stopLegacyForMusic(); music.setMusicPreferred(true); music.next(); tick() }

    fun musicPrev() = post { stopLegacyForMusic(); music.setMusicPreferred(true); music.previous(); tick() }

    fun musicSeekFraction(fraction: Float) = post { music.seekToFraction(fraction) }

    fun musicSeekMs(ms: Long) = post { music.seekToMs(ms) }

    fun musicCycleRepeat() = post { music.cycleRepeat(); tick() }

    fun musicCycleShuffle() = post { music.toggleShuffle(); tick() }

    fun musicToggleLoudnessMatch() = post {
        music.setLoudnessMatch(!music.snapshot.loudnessMatch)
        lastStaticSig = ""
        lastSmartSig = ""
        tick()
    }

    /** Plays a library selection (ids in display order) starting at [startId]. */
    fun musicPlayFrom(ids: List<String>, startId: String) = post {
        stopLegacyForMusic()
        music.setMusicPreferred(true)
        lastStaticSig = ""
        lastSmartSig = ""
        tick()
        music.playFrom(ids, startId)
        tick()
    }

    fun musicPlayTrack(trackId: String) = post {
        val track = music.library.track(trackId) ?: return@post
        val ids = music.library.sorted(music.snapshot.sort).map { it.id }
        stopLegacyForMusic()
        music.setMusicPreferred(true)
        lastStaticSig = ""
        lastSmartSig = ""
        tick()
        music.playFrom(ids.ifEmpty { listOf(track.id) }, startId = track.id)
        tick()
    }

    fun musicAddToQueue(trackId: String) = post { music.addToQueue(trackId); tick() }

    fun musicRemoveFromQueue(index: Int) = post { music.removeFromQueue(index); tick() }

    fun musicClearQueue() = post { music.clearQueue(); tick() }

    fun musicRemoveFromLibrary(trackId: String) = post { music.removeFromLibrary(trackId); tick() }

    fun musicSetSort(key: String) = post { music.setSort(com.sonicsphere.core.music.TrackSort.fromKey(key)); tick() }

    fun musicImport(uris: List<Uri>) = post { music.importUris(uris); tick() }

    /** Legacy internal demo player (tools drawer): stops the music player first. */
    fun playLegacyDemo() = post {
        if (music.snapshot.playing || music.snapshot.playWhenReady) music.pause()
        music.setMusicPreferred(false)
        startPlayback()
    }

    fun stopLegacyPlayback() = post { stopPlayback() }

    private fun startPlayback() {
        if (playing) return
        if (music.snapshot.playing || music.snapshot.playWhenReady) music.pause()
        if (!ensureService()) {
            tick()
            return
        }
        playing = true
        // Capture mode never takes the audio focus: doing so would pause the very app we capture.
        if (sourceKind != SourceKind.EXTERNAL_CAPTURE) requestAudioFocus()
        startPlaybackThread()
        tick()
    }

    private fun stopPlayback() {
        if (!playing) return
        playing = false
        stopPlaybackThread()
        abandonAudioFocus()
        tick()
    }

    fun setBypass(value: Boolean) {
        post { bypass = value; saveSettings(); tick() }
    }

    fun toggleBypass() {
        post { bypass = !bypass; saveSettings(); tick() }
    }

    fun selectMode(id: ModeId) {
        post {
            // v0.7.1: the base spatial mode and the automation mode are independent.
            // Selecting 3D/4D/8D/16D/360 never stops MIX or SMART and never restarts them.
            val next = SpatialSelection.select(SpatialSelection.State(activeMode, automation), id)
            activeMode = next.activeMode
            activeProfileId = null
            activeProfileName = null
            // A static selection leaves bypass so the chosen mode is audible; under automation
            // the bypass switch is left untouched (only the spatial mode changes).
            if (!next.automationActive) bypass = false
            lastStaticSig = ""
            saveSettings()
            tick()
        }
    }

    fun setMasterIntensity(value: Float) {
        post { masterIntensity = value.coerceIn(0f, 1.5f); lastStaticSig = ""; saveSettings(); tick() }
    }

    fun setMasterGainDb(value: Float) {
        post { masterGainDb = value.coerceIn(-12f, 12f); lastStaticSig = ""; saveSettings(); tick() }
    }

    /** Replaces the custom layers (also switches to CUSTOM mode) and persists them. */
    fun setCustomLayers(layers: List<LayerConfig>) {
        post {
            customLayers = layers.mapIndexed { i, l -> l.copy(params = EffectSpecs.sanitize(l.type, l.params), mix = l.mix.coerceIn(0f, 1f), gainDb = l.gainDb.coerceIn(-24f, 12f), order = i) }
            // Same rule as selectMode: the base mode changes, the automation mode is preserved.
            activeMode = ModeId.CUSTOM
            activeProfileId = null
            activeProfileName = null
            if (automation == "NONE") bypass = false
            lastStaticSig = ""
            saveSettings()
            tick()
        }
    }

    // ------------------------------------------------------------------ MIX
    fun startMix() {
        post {
            automation = "MIX"
            smartDecision = null
            lastMixSig = ""
            mix.updateConfig(mixConfig)
            // Resume on the persisted scene (the scene is part of the saved MIX state).
            val scene = automationState.mixSceneIndex.coerceIn(0, max(0, mixConfig.scenes.size - 1))
            mix.start(nowMs(), scene)
            lastPersistedMixScene = scene
            lastPersistedMixPaused = false
            lastPersistedMixLocked = false
            automationState = automationState.copy(mixSceneIndex = scene, mixPaused = false, mixLocked = false)
            saveSettings()
            tick()
        }
    }

    fun stopMix() {
        post {
            if (automation == "MIX") {
                automation = "NONE"
                mix.stop()
                lastStaticSig = ""
                lastMixSig = ""
                lastMixFrame = null
                // The scene is kept for the next start; pause and lock are engine-transient.
                automationState = automationState.copy(mixPaused = false, mixLocked = false)
                lastPersistedMixPaused = false
                lastPersistedMixLocked = false
                saveSettings()
            }
            tick()
        }
    }

    fun pauseMix(paused: Boolean) {
        post { if (paused) mix.pause(nowMs()) else mix.resume(nowMs()); tick() }
    }

    fun lockMix(locked: Boolean) {
        post { if (locked) mix.lock(nowMs()) else mix.unlock(nowMs()); tick() }
    }

    fun forceMixScene(index: Int) {
        post { mix.forceScene(nowMs(), index); tick() }
    }

    fun updateMixConfig(cfg: MixConfig) {
        post {
            mixConfig = cfg
            automationState = automationState.copy(
                mixSceneIndex = automationState.mixSceneIndex.coerceIn(0, max(0, cfg.scenes.size - 1)),
            )
            mix.updateConfig(cfg)
            saveSettings()
            tick()
        }
    }

    // ------------------------------------------------------------------ SMART
    fun startSmart() {
        post {
            automation = "SMART"
            smart.updateConfig(smartConfig)
            smart.reset()
            smartDecision = null
            lastSmartSig = ""
            // v0.37: SMART is active from the first audio block: push a safe active scene now.
            val startup = smart.spatialSystem40.startupDirective(smartConfig.atmosphereStyle, nowMs())
            engine.setMusicSpatialV042(startup)
            smart.spatialTelemetryV040 = engine.musicSpatialTelemetryV042()
            saveSettings()
            tick()
        }
    }

    fun stopSmart() {
        post {
            if (automation == "SMART") {
                automation = "NONE"
                smartDecision = null
                lastStaticSig = ""
                beatPulse = 0f
                engine.beatPulse = 0f
                engine.setAtmosphere(false, null)
                lastAtmoPushed = false
                saveSettings()
            }
            tick()
        }
    }

    fun updateSmartConfig(cfg: SmartConfig) {
        post {
            smartConfig = cfg
            smart.updateConfig(cfg)
            lastSmartSig = ""
            saveSettings()
            tick()
        }
    }

    /**
     * v0.20: selects the SMART Immersive style WITHOUT silently enabling the bus or starting
     * SMART. If SMART is already running with the ambience active, the style change is applied
     * progressively (SmartImmersiveSystem smoothing, mixer cap ramp, no engine reset, no cut).
     */
    fun selectAtmosphereStyle(style: AtmosphereStyle) {
        post {
            val smartRunning = automation == "SMART"
            val wasApplied = smartRunning && smartConfig.atmosphereEnabled
            smartConfig = smartConfig.copy(atmosphereStyle = style)
            smart.updateConfig(smartConfig)
            if (wasApplied) {
                // Live style change: keep the active bed and crossfade smoothly to the new palette.
                message = "SMART Immersive : ${style.displayName} sélectionné, appliqué progressivement"
            } else if (smartRunning) {
                message = "${style.displayName} sélectionné. Activez SMART Immersive pour l'appliquer."
            } else {
                message = "${style.displayName} sélectionné. Démarrez SMART Immersive pour l'appliquer."
            }
            saveSettings()
            tick()
        }
    }

    /**
     * v0.20: explicit activation switch of the SMART Immersive ambience.
     *  - SMART off: starts SMART and enables the ambience (explicit user request).
     *  - SMART on, ambience off: enables the ambience without restarting SMART.
     *  - SMART on, ambience on: disables it immediately and reliably (bus silent next block).
     */
    fun toggleSmartImmersive() {
        post {
            if (automation == "SMART") {
                val next = !smartConfig.atmosphereEnabled
                smartConfig = smartConfig.copy(atmosphereEnabled = next)
                smart.updateConfig(smartConfig)
                if (next) {
                    message = "SMART Immersive activé : ${smartConfig.atmosphereStyle.displayName}"
                } else {
                    engine.setAtmosphere(false, null)
                    engine.setMusicSpatialV026(null)
                    engine.setMusicSpatialV028(null)
                    engine.setMusicSpatialV031(null)
                    engine.setMusicSpatialV033(null)
                    engine.setMusicSpatialV036(null)
                    engine.setMusicSpatialV042(null)
                    engine.setMusicSpatial(null)
                    smart.lookaheadStreamV035 = null
                    smart.lookaheadStreamV040 = null
                    smart.spatialTelemetryV035 = null
                    smart.spatialTelemetryV040 = null
                    smart.spatialTelemetryV026 = null
                    smart.spatialTelemetryV028 = null
                    smart.spatialTelemetryV031 = null
                    smart.spatialTelemetryV033 = null
                    lastAtmoPushed = false
                    diagLastEnabled = false
                    message = "SMART Immersive désactivé : musique d'origine, sans ajout sonore"
                }
            } else {
                smartConfig = smartConfig.copy(atmosphereEnabled = true)
                automation = "SMART"
                smart.updateConfig(smartConfig)
                smart.reset()
                smartDecision = null
                lastSmartSig = ""
                // v0.37: immediate active SAFE scene (first block uses SMART parameters).
                val startup = smart.spatialSystem40.startupDirective(smartConfig.atmosphereStyle, nowMs())
                engine.setMusicSpatialV042(startup)
                smart.spatialTelemetryV040 = engine.musicSpatialTelemetryV042()
                message = "SMART Immersive activé : première scène active (analyse du flux en cours)"
            }
            saveSettings()
            tick()
        }
    }

    /** v0.8: switches the SMART personality (BALANCED = SMART Balanced, IMMERSIVE = SMART Immersive). */
    fun setSmartPersonality(name: String) {
        post {
            val p = SmartPersonality.parse(name)
            if (smartConfig.personality != p) {
                smartConfig = smartConfig.copy(personality = p)
                smart.updateConfig(smartConfig)
                lastSmartSig = ""
                message = "Directeur SMART : ${p.label}"
                saveSettings()
                tick()
            }
        }
    }

    fun lockSmart(locked: Boolean, profile: ModeId? = null) {
        post {
            // Locking without an explicit profile keeps the profile SMART is currently applying,
            // and persists it so a restart stays locked on the same profile.
            val effective = if (locked) (profile ?: smartDecision?.profile ?: smart.current().profile) else null
            smartConfig = smartConfig.copy(locked = locked, lockedProfile = effective)
            smart.updateConfig(smartConfig)
            lastSmartSig = ""
            saveSettings()
            tick()
        }
    }

    fun clearSmartHistory() {
        post { smart.clearHistory(); tick() }
    }

    // ------------------------------------------------------------------ profiles
    private fun refreshProfiles() { _profiles.value = profileStore.all() }

    fun applyProfile(profile: Profile) {
        post {
            automation = "NONE"
            mix.stop()
            smartDecision = null
            activeProfileId = profile.id
            activeProfileName = profile.name
            activeMode = profile.modeId
            masterIntensity = profile.masterIntensity.coerceIn(0f, 1.5f)
            masterGainDb = profile.masterGainDb.coerceIn(-24f, 12f)
            if (profile.id.startsWith("mode_")) {
                bypass = profile.modeId == ModeId.ORIGINAL
            } else {
                customLayers = profile.layers
                if (profile.modeId != ModeId.CUSTOM && profile.layers.isEmpty()) {
                    customLayers = Modes.spec(profile.modeId).layers
                }
                activeMode = if (profile.modeId == ModeId.ORIGINAL) ModeId.ORIGINAL else ModeId.CUSTOM
                bypass = profile.modeId == ModeId.ORIGINAL
            }
            profile.mix?.let { mixConfig = it; mix.updateConfig(it) }
            profile.smart?.let { smartConfig = it; smart.updateConfig(it) }
            lastStaticSig = ""; lastSmartSig = ""
            saveSettings()
            message = "Profil « ${profile.name} » appliqué"
            tick()
        }
    }

    fun saveCurrentProfile(name: String, description: String = "", existingId: String? = null): Profile {
        val existing = existingId?.let { profileStore.byId(it) }
        val mode = activeMode
        val layers = if (mode == ModeId.CUSTOM) customLayers else Modes.adaptForRoute(Modes.spec(mode), effectiveRoute())
        val saved = profileStore.saveAsProfile(
            existingId = existingId, name = name, description = description, modeId = mode,
            layers = layers, masterIntensity = masterIntensity, masterGainDb = masterGainDb,
            mix = existing?.mix, smart = existing?.smart, tags = existing?.tags ?: emptyList(),
        )
        refreshProfiles()
        activeProfileId = saved.id
        activeProfileName = saved.name
        lastStaticSig = ""
        saveSettings()
        tick()
        return saved
    }

    fun toggleFavorite(id: String) {
        val p = profileStore.byId(id) ?: return
        profileStore.setFavorite(id, !p.favorite)
        refreshProfiles()
    }

    fun deleteProfile(id: String): Boolean {
        val ok = profileStore.delete(id)
        if (ok) {
            if (activeProfileId == id) {
                activeProfileId = null
                activeProfileName = null
                lastStaticSig = ""
            }
            refreshProfiles()
            saveSettings()
            post { tick() }
        }
        return ok
    }

    fun duplicateProfile(id: String) {
        val copy = profileStore.duplicate(id)
        refreshProfiles()
        if (copy != null) post { message = "Profil dupliqué : ${copy.name}"; tick() }
    }

    fun renameProfile(id: String, name: String) {
        val updated = profileStore.rename(id, name)
        if (updated != null) {
            if (activeProfileId == id) activeProfileName = updated.name
            refreshProfiles()
            saveSettings()
            post { tick() }
        }
    }

    /** v0.8: overwrites a custom preset with the current engine settings (mode, layers, intensity, gain). */
    fun updateProfileFromCurrent(id: String) {
        post {
            val existing = profileStore.byId(id) ?: return@post
            if (existing.builtIn) {
                message = "Preset système protégé : duplication uniquement."
                tick()
                return@post
            }
            val mode = activeMode
            val layers = if (mode == ModeId.CUSTOM) customLayers else Modes.adaptForRoute(Modes.spec(mode), effectiveRoute())
            val updated = profileStore.upsert(existing.copy(
                modeId = mode, layers = layers, masterIntensity = masterIntensity.coerceIn(0f, 1.5f),
                masterGainDb = masterGainDb.coerceIn(-24f, 12f),
            ))
            refreshProfiles()
            if (activeProfileId == id) activeProfileName = updated.name
            lastStaticSig = ""; lastSmartSig = ""
            message = "Preset mis à jour : ${updated.name}"
            tick()
        }
    }

    /** v0.8: resets a custom preset to the default settings of its mode (keeps its name and id). */
    fun resetProfile(id: String) {
        post {
            val existing = profileStore.byId(id) ?: return@post
            if (existing.builtIn) {
                message = "Preset système protégé : duplication uniquement."
                tick()
                return@post
            }
            val layers = if (existing.modeId == ModeId.CUSTOM) emptyList() else Modes.spec(existing.modeId).layers
            val updated = profileStore.upsert(existing.copy(
                layers = layers, masterIntensity = 1f, masterGainDb = 0f, mix = null, smart = null,
            ))
            refreshProfiles()
            if (activeProfileId == id) {
                applyProfile(updated)
            }
            message = "Preset réinitialisé sur les réglages du mode : ${updated.name}"
            tick()
        }
    }

    fun importProfileJson(json: String): ImportResult {
        val res = profileStore.importProfile(json)
        refreshProfiles()
        return res
    }

    fun exportProfile(id: String): String? = profileStore.exportProfile(id)

    /** Exported JSON containing every user profile (built-in modes and demos are excluded). */
    fun exportAllProfiles(): String = profileStore.exportAll()

    /** Imports a single exported profile or a full store export. Returns a user-facing message. */
    fun importProfilesJson(json: String): String {
        val trimmed = json.trim()
        val isStoreExport = runCatching { JSONObject(trimmed).optString("format") == ProfileCodec.STORE_FORMAT }.getOrDefault(false)
        if (isStoreExport) {
            val count = profileStore.importMany(trimmed)
            refreshProfiles()
            return if (count > 0) "$count profil(s) importé(s)" else "Aucun profil importable dans ce fichier."
        }
        return when (val res = profileStore.importProfile(trimmed)) {
            is ImportResult.Success -> {
                refreshProfiles()
                val warn = if (res.warnings.isNotEmpty()) " (${res.warnings.size} avertissement(s))" else ""
                "Profil importé : ${res.profile.name}$warn"
            }
            is ImportResult.Failure -> "Import impossible : ${res.reason}"
        }
    }

    // ------------------------------------------------------------------ Auto EQ

    /**
     * Starts a short spectral measurement of the pre-DSP signal. At the end of
     * the window the computed corrections are written into a Graphic EQ layer
     * and the engine switches to CUSTOM so the result is really applied.
     */
    fun runAutoEq() {
        post {
            if (!playing && !music.snapshot.playing) {
                message = "Démarrez la lecture pour lancer Auto EQ."
                tick()
                return@post
            }
            if (autoEqPending) {
                message = "Auto EQ : analyse déjà en cours…"
                tick()
                return@post
            }
            // SMART already feeds the analyzer continuously; otherwise start a fresh measurement window.
            if (automation != "SMART") smart.analyzer.reset()
            autoEqPending = true
            autoEqDeadlineMs = nowMs() + AUTO_EQ_ANALYSIS_MS
            autoEqReport = ""
            message = "Auto EQ : analyse du signal en cours…"
            tick()
        }
    }

    /** Control thread only: computes the corrections and applies them to the CUSTOM graph. */
    private fun finishAutoEq() {
        val m = smart.analyzer.current()
        if (!m.valid) {
            autoEqReport = "Auto EQ : pas assez de signal analysé — aucune correction appliquée."
            message = autoEqReport
            return
        }
        val gains = AutoEq.compute(m.bandShareDb, m.valid)
        if (!AutoEq.hasCorrection(gains)) {
            autoEqReport = "Auto EQ : ${AutoEq.describe(gains)}"
            message = autoEqReport
            return
        }
        val params = (0 until AutoEq.BANDS).associate { "band$it" to gains[it] }
        val idx = customLayers.indexOfFirst { it.type == EffectType.CUSTOM_EQ }
        val updated = if (idx >= 0) {
            customLayers.toMutableList().also { it[idx] = it[idx].copy(enabled = true, mix = 1f, params = params) }
        } else {
            customLayers + LayerConfig(id = "custom_eq_auto", type = EffectType.CUSTOM_EQ, enabled = true, mix = 1f, params = params, order = customLayers.size)
        }
        automation = "NONE"
        mix.stop()
        smartDecision = null
        customLayers = updated
        activeMode = ModeId.CUSTOM
        activeProfileId = null
        activeProfileName = null
        bypass = false
        lastStaticSig = ""
        saveSettings()
        autoEqReport = "Auto EQ appliqué (mode CUSTOM) : ${AutoEq.describe(gains)}"
        message = autoEqReport
    }

    // ------------------------------------------------------------------ sources
    private fun buildInternalSource() {
        when (sourceKind) {
            SourceKind.DEMO_SYNTH -> {
                if (demoSynth == null) demoSynth = DemoSynthSource(SAMPLE_RATE)
                pendingSource = demoSynth
            }
            SourceKind.TEST_TONE -> {
                if (testTone == null) testTone = TestToneSource(SAMPLE_RATE, testToneHz)
                testTone?.freqHz = testToneHz
                pendingSource = testTone
            }
            SourceKind.WAV_FILE -> {
                pendingSource = wavResampled
            }
            SourceKind.EXTERNAL_CAPTURE -> { /* pulled from capture ring */ }
        }
        sourceKindVolatile = sourceKind
    }

    fun setSource(kind: SourceKind) {
        post {
            if (kind == SourceKind.WAV_FILE && wavResampled == null) {
                message = "Importez d'abord un fichier WAV."
                tick(); return@post
            }
            if (kind == SourceKind.EXTERNAL_CAPTURE) {
                message = "La capture externe demande un consentement (bouton Démarrer la capture)."
                tick(); return@post
            }
            if (sourceKind == SourceKind.EXTERNAL_CAPTURE) resetCaptureSessionState("Capture arrêtée (changement de source).")
            sourceKind = kind
            captureStatus = if (capture == null) initialCaptureStatus() else captureStatus
            buildInternalSource()
            saveSettings()
            tick()
        }
    }

    fun setTestToneHz(hz: Float) {
        post {
            testToneHz = hz.coerceIn(40f, 4000f)
            testTone?.freqHz = testToneHz
            saveSettings(); tick()
        }
    }

    /** Loads a WAV file from a content URI on a worker thread. */
    fun loadWavFromUri(uri: Uri, onDone: (Boolean, String) -> Unit) {
        Thread {
            var ok = false
            var msg = ""
            try {
                var bytes: ByteArray? = appContext.contentResolver.openInputStream(uri)?.use { input ->
                    val buf = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(64 * 1024)
                    var total = 0
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0) break
                        total += n
                        if (total > MAX_WAV_BYTES) throw IllegalStateException("Fichier WAV trop volumineux (max 48 Mo)")
                        buf.write(chunk, 0, n)
                    }
                    buf.toByteArray()
                }
                if (bytes == null) {
                    msg = "Impossible d'ouvrir le fichier."
                } else {
                    val data = WavLoader.load(bytes, MAX_WAV_FRAMES)
                    bytes = null // let the raw file buffer be collected before a possible resample
                    if (data == null) {
                        msg = "Format WAV non pris en charge ou fichier trop long (max 125 s ; PCM 8/16/24/32 bits ou flottant 32 bits attendu)."
                    } else {
                        val outFrames = data.frames.toLong() * SAMPLE_RATE / data.sampleRate
                        if (outFrames > MAX_WAV_FRAMES) {
                            msg = "Fichier WAV trop long après rééchantillonnage à 48 kHz (max 125 s)."
                        } else {
                            val res = if (data.sampleRate == SAMPLE_RATE) data else WavLoader.resample(data, SAMPLE_RATE)
                            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "audio.wav"
                            post {
                                if (capture != null) resetCaptureSessionState("Capture arrêtée (chargement WAV).")
                                wavResampled = WavSource(res, loop = true)
                                wavName = name
                                sourceKind = SourceKind.WAV_FILE
                                buildInternalSource()
                                saveSettings()
                                message = "WAV chargé : $name (${"%.1f".format(res.durationSec)} s)"
                                tick()
                            }
                            ok = true
                            msg = name
                        }
                    }
                }
            } catch (t: Throwable) {
                msg = "Lecture WAV impossible : ${t.message?.take(80) ?: "erreur"}"
            }
            mainHandler.post { onDone(ok, msg) }
        }.start()
    }

    // ------------------------------------------------------------------ external capture
    private fun initialCaptureStatus(): CaptureStatus {
        val granted = appContext.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return if (granted) CaptureStatus.READY else CaptureStatus.NEEDS_PERMISSION
    }

    /**
     * Called by the UI after the user granted the MediaProjection consent
     * dialog. The service is started with the mediaProjection type first, then
     * [beginCaptureInternal] is invoked from the service.
     */
    fun requestExternalCapture(resultCode: Int, data: Intent) {
        if (resultCode != Activity.RESULT_OK) {
            captureStatus = CaptureStatus.ERROR
            captureMessage = "Consentement MediaProjection refusé ou annulé."
            post { tick() }
            return
        }
        CaptureJournal.clear()
        captureRequested = true
        captureConsentGranted = true
        captureServiceForeground = false
        captureServiceError = ""
        captureInitAttempted = false
        captureRecordInitError = ""
        captureInterrupted = false
        lastCaptureDspRenderAtMs = 0L
        lastCaptureOutputWriteAtMs = 0L
        captureDspPeak = 0f
        lastCaptureTelemetry = CaptureTelemetry()
        captureStartMs = SystemClock.elapsedRealtime()
        captureStatus = CaptureStatus.STARTING
        captureMessage = "Démarrage de la capture…"
        val playback = playbackMonitor.snapshot()
        CaptureJournal.add("Hub", "demande de capture : consentement OK (resultCode=$resultCode, écran entier) ; ${playback.summary()}")
        val intent = Intent(appContext, AudioService::class.java)
            .setAction(AudioService.ACTION_START_CAPTURE)
            .putExtra(AudioService.EXTRA_RESULT_CODE, resultCode)
            .putExtra(AudioService.EXTRA_RESULT_DATA, data)
        try {
            ContextCompat.startForegroundService(appContext, intent)
        } catch (t: Throwable) {
            Log.w(TAG, "capture service start refused", t)
            captureServiceError = "startForegroundService refusé : ${t.javaClass.simpleName}: ${t.message?.take(160) ?: ""}"
            CaptureJournal.add("Hub", captureServiceError)
            captureStatus = CaptureStatus.ERROR
            captureMessage = "Android a refusé de démarrer la capture (service en arrière-plan bloqué)."
            post { tick() }
        }
    }

    /** Called on the main thread by [AudioService] once the FGS is foreground with mediaProjection type. */
    fun beginCaptureInternal(resultCode: Int, data: Intent) {
        captureServiceForeground = true
        captureInitAttempted = true
        captureStartMs = SystemClock.elapsedRealtime()
        CaptureJournal.add("Hub", "service de capture au premier plan (types mediaPlayback + mediaProjection) prêt")
        try {
            val mpm = appContext.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            CaptureJournal.add("Hub", "getMediaProjection(resultCode=$resultCode)")
            val projection = mpm.getMediaProjection(resultCode, data)
            if (projection == null) {
                captureServiceForeground = false
                captureInterrupted = true
                captureStatus = CaptureStatus.ERROR
                captureMessage = "Consentement refusé ou projection indisponible."
                CaptureJournal.add("Hub", "getMediaProjection a renvoyé null : consentement refusé ou expiré")
                post { tick() }
                return
            }
            stopCaptureInternal()
            mediaProjection = projection
            val cap = ExternalCapture(appContext)
            lastCaptureTelemetry = CaptureTelemetry()
            val started = cap.start(projection, SAMPLE_RATE) { status, msg -> onCaptureStatus(status, msg) }
            if (!started) {
                lastCaptureTelemetry = cap.telemetry
                if (captureRecordInitError.isBlank()) captureRecordInitError = cap.telemetry.lastError.ifBlank { captureMessage }
                captureServiceForeground = false
                CaptureJournal.add("Hub", "AudioRecord n'a pas démarré : ${captureRecordInitError.ifBlank { captureMessage }}")
                try { projection.stop() } catch (_: Throwable) {}
                mediaProjection = null
                post { tick() }
                return
            }
            capture = cap
            captureStatus = CaptureStatus.ACTIVE
            captureMessage = "Capture active (bêta) : le son des applications compatibles est traité, le son original continue d'être joué par la source."
            val playback = playbackMonitor.snapshot()
            CaptureJournal.add("Hub", "AudioRecord en cours d'enregistrement ; ${playback.summary()}")
            post {
                sourceKind = SourceKind.EXTERNAL_CAPTURE
                sourceKindVolatile = sourceKind
                if (music.snapshot.playing || music.snapshot.playWhenReady) music.pause()
                // Never request the audio focus here: it would pause YouTube / Musicolet.
                abandonAudioFocus()
                if (!playing) {
                    if (ensureService()) {
                        playing = true
                        startPlaybackThread()
                    }
                }
                tick()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "capture start failed", t)
            captureServiceForeground = false
            captureServiceError = "getMediaProjection : ${t.javaClass.simpleName}: ${t.message?.take(160) ?: ""}"
            captureStatus = CaptureStatus.ERROR
            captureMessage = "Capture impossible : ${t.javaClass.simpleName} — ${t.message?.take(90) ?: ""}"
            CaptureJournal.add("Hub", captureServiceError)
            post { tick() }
        }
    }

    /**
     * Status callback of [ExternalCapture]. Never lets a stopped capture fall back silently to a
     * playing demo: stopping sets playing=false and closes the playback thread.
     */
    private fun onCaptureStatus(status: CaptureStatus, msg: String) {
        captureMessage = msg
        when (status) {
            CaptureStatus.STOPPED -> {
                lastCaptureTelemetry = capture?.telemetry ?: lastCaptureTelemetry
                captureStatus = status
                captureInterrupted = true
                captureServiceForeground = false
                CaptureJournal.add("Hub", "capture arrêtée : $msg")
                post {
                    if (sourceKind == SourceKind.EXTERNAL_CAPTURE) {
                        sourceKind = SourceKind.DEMO_SYNTH
                        buildInternalSource()
                    }
                    capture = null
                    if (playing) {
                        playing = false
                        stopPlaybackThread()
                        abandonAudioFocus()
                        message = "Capture arrêtée : lecture mise en pause."
                    }
                    tick()
                }
            }
            CaptureStatus.ACTIVE -> {
                captureStatus = status
                post { tick() }
            }
            CaptureStatus.ERROR, CaptureStatus.UNSUPPORTED, CaptureStatus.NEEDS_PERMISSION -> {
                captureStatus = status
                if (!captureInitAttempted || capture == null) captureRecordInitError = msg
                captureServiceForeground = false
                CaptureJournal.add("Hub", "échec de capture ($status) : $msg")
                post { tick() }
            }
            else -> {
                captureStatus = status
                post { tick() }
            }
        }
    }

    private fun stopCaptureInternal() {
        try { capture?.stop() } catch (_: Throwable) {}
        capture = null
        try { mediaProjection?.stop() } catch (_: Throwable) {}
        mediaProjection = null
    }

    /** Closes the capture session immediately (control thread) and resets its diagnostic state. */
    private fun resetCaptureSessionState(idleMessage: String) {
        lastCaptureTelemetry = capture?.telemetry ?: lastCaptureTelemetry
        stopCaptureInternal()
        captureRequested = false
        captureConsentGranted = false
        captureServiceForeground = false
        captureServiceError = ""
        captureInitAttempted = false
        captureRecordInitError = ""
        captureInterrupted = false
        lastCaptureDspRenderAtMs = 0L
        lastCaptureOutputWriteAtMs = 0L
        captureDspPeak = 0f
        captureStatus = initialCaptureStatus()
        captureMessage = idleMessage
        CaptureJournal.add("Hub", "session de capture fermée : $idleMessage")
    }

    /**
     * User stop: closes the capture and stops playback. The demo source is never started silently
     * in place of the stopped capture.
     */
    fun stopExternalCapture() {
        mainHandler.post {
            resetCaptureSessionState("Capture arrêtée.")
            post {
                if (sourceKind == SourceKind.EXTERNAL_CAPTURE) {
                    sourceKind = SourceKind.DEMO_SYNTH
                    buildInternalSource()
                }
                if (playing) {
                    playing = false
                    stopPlaybackThread()
                    abandonAudioFocus()
                    message = "Capture arrêtée — lecture arrêtée."
                }
                tick()
            }
        }
    }

    // ------------------------------------------------------------------ settings
    fun setOutputOverride(route: OutputRoute?) {
        post { outputOverride = route; lastStaticSig = ""; lastSmartSig = ""; saveSettings(); tick() }
    }

    fun setPreferLowLatency(enabled: Boolean) {
        post {
            preferLowLatency = enabled
            saveSettings()
            message = if (playing) "Le mode basse latence sera appliqué à la prochaine lecture." else ""
            tick()
        }
    }

    fun setEnergyMode(enabled: Boolean) {
        post { energyMode = enabled; saveSettings(); tick() }
    }

    fun setOverlayEnabled(enabled: Boolean) {
        post {
            val intent = Intent(appContext, com.sonicsphere.overlay.OverlayService::class.java)
            if (enabled) {
                // The permission is checked before starting the foreground service; without it
                // Android would refuse the overlay window. Open the system settings page so the
                // user can grant it, and explain what happened.
                if (!runCatching { Settings.canDrawOverlays(appContext) }.getOrDefault(false)) {
                    overlayEnabled = false
                    overlayStarting = false
                    message = "Autorisez « Afficher par-dessus les autres applications » pour Sonic Sphere, puis réactivez l'overlay."
                    openOverlayPermissionSettings()
                    tick()
                    return@post
                }
                intent.action = com.sonicsphere.overlay.OverlayService.ACTION_SHOW
                try {
                    // Foreground service (type specialUse): the overlay and its controls stay alive
                    // while other apps are in front, without relying on the audio service.
                    // v0.8: never report "active" before the service confirms the window is shown.
                    overlayEnabled = false
                    overlayStarting = true
                    message = "Démarrage de l'overlay…"
                    ContextCompat.startForegroundService(appContext, intent)
                } catch (t: Throwable) {
                    Log.w(TAG, "overlay start failed", t)
                    overlayEnabled = false
                    overlayStarting = false
                    message = "Android a refusé de démarrer l'overlay : ${t.javaClass.simpleName}. L'application reste utilisable sans overlay."
                }
            } else {
                overlayEnabled = false
                overlayStarting = false
                try { appContext.stopService(intent) } catch (_: Throwable) {}
                message = "Overlay désactivé"
            }
            tick()
        }
    }

    /** Called by [com.sonicsphere.overlay.OverlayService] once the overlay window is really shown or refused. */
    fun onOverlayServiceState(running: Boolean, detail: String? = null) {
        post {
            overlayEnabled = running
            overlayStarting = false
            if (!detail.isNullOrBlank()) message = detail
            tick()
        }
    }

    /** Opens the Android "Display over other apps" settings page for Sonic Sphere. */
    fun openOverlayPermissionSettings() {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + appContext.packageName),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
        } catch (t: Throwable) {
            Log.w(TAG, "overlay permission settings unavailable", t)
            message = "Réglages d'overlay introuvables sur cet appareil."
            post { tick() }
        }
    }

    /** Called by the overlay when the user closes it from its own UI. */
    fun onOverlayClosedByUser() {
        post { overlayEnabled = false; overlayStarting = false; saveSettings(); tick() }
    }

    fun clearTransientMessage() { post { message = "" } }

    // ------------------------------------------------------------------ head tracking

    /** Applies the current configuration. Control thread only. */
    private fun applyHeadTrackingLocked() {
        val effective = HeadTracking.effectiveMethod(HeadTrackingConfig(headEnabled, headMethod, headSensitivity), headSensorDetail)
        if (headEnabled && effective == HeadTrackingMethod.PHONE_SENSOR) {
            headProcessor.sensitivity = headSensitivity
        } else {
            try { headTracker?.stop() } catch (_: Throwable) {}
            headSensorRunning = false
            headProcessor.reset()
            headYawDeg = 0f
            headPitchDeg = 0f
            engine.setHeadPose(0f, 0f)
        }
        syncHeadSensorLocked()
    }

    /**
     * The orientation sensor only runs while a stream is really playing and the
     * phone-sensor method is active: it stops on pause to save battery.
     */
    private fun syncHeadSensorLocked() {
        val effective = HeadTracking.effectiveMethod(HeadTrackingConfig(headEnabled, headMethod, headSensitivity), headSensorDetail)
        val shouldRun = headEnabled && (playing || music.snapshot.playing) && effective == HeadTrackingMethod.PHONE_SENSOR && headTracker?.isAvailable == true
        if (shouldRun && !headSensorRunning) {
            headProcessor.recenter()
            headTracker?.start()
            headSensorRunning = true
        } else if (!shouldRun && headSensorRunning) {
            try { headTracker?.stop() } catch (_: Throwable) {}
            headSensorRunning = false
            headProcessor.recenter()
            headYawDeg = 0f
            headPitchDeg = 0f
            engine.setHeadPose(0f, 0f)
        }
    }

    /** Called by the sensor thread for each raw orientation sample (device orientation in degrees). */
    private fun onHeadOrientation(rawYawDeg: Float, rawPitchDeg: Float, dtSec: Float) {
        if (!headEnabled) return
        val effective = HeadTracking.effectiveMethod(HeadTrackingConfig(true, headMethod, headSensitivity), headSensorDetail)
        if (effective != HeadTrackingMethod.PHONE_SENSOR) return
        headProcessor.sensitivity = headSensitivity
        headProcessor.process(rawYawDeg, rawPitchDeg, dtSec)
        headYawDeg = headProcessor.yawDeg
        headPitchDeg = headProcessor.pitchDeg
        engine.setHeadPose(headYawDeg, headPitchDeg)
    }

    fun setHeadTrackingEnabled(enabled: Boolean) {
        post {
            headEnabled = enabled
            applyHeadTrackingLocked()
            saveSettings()
            tick()
        }
    }

    fun setHeadMethod(method: HeadTrackingMethod) {
        post {
            if (!HeadTracking.isAvailable(method, headSensorDetail)) {
                message = when (method) {
                    HeadTrackingMethod.CAMERA -> "Suivi par caméra non disponible : non implémenté dans cette version."
                    HeadTrackingMethod.NATIVE_DEVICE -> "Aucun périphérique natif à suivi de tête pris en charge dans cette version."
                    HeadTrackingMethod.PHONE_SENSOR -> "Aucun capteur d'orientation sur cet appareil : spatialisation simulée uniquement."
                    else -> ""
                }
                tick()
                return@post
            }
            headMethod = method
            applyHeadTrackingLocked()
            saveSettings()
            tick()
        }
    }

    fun setHeadSensitivity(value: Float) {
        post {
            headSensitivity = value.coerceIn(HeadTrackingProcessor.MIN_SENSITIVITY, HeadTrackingProcessor.MAX_SENSITIVITY)
            headProcessor.sensitivity = headSensitivity
            saveSettings()
            tick()
        }
    }

    fun recenterHead() {
        post {
            headProcessor.recenter()
            headYawDeg = 0f
            headPitchDeg = 0f
            engine.setHeadPose(0f, 0f)
            val effective = HeadTracking.effectiveMethod(HeadTrackingConfig(headEnabled, headMethod, headSensitivity), headSensorDetail)
            if (headEnabled && effective == HeadTrackingMethod.PHONE_SENSOR) headTracker?.recenter()
            message = "Scène sonore recentrée"
            tick()
        }
    }

    // ------------------------------------------------------------------ appearance & learning
    fun setAccent(key: String) {
        post { accentKey = if (key in ACCENTS) key else "azure"; saveSettings(); tick() }
    }

    fun setDefaultVisualizer(key: String) {
        post { defaultVisualizer = if (key in VISUALIZERS) key else "sonic_core"; saveSettings(); tick() }
    }

    fun setVisualMode(mode: String) {
        post { visualMode = if (mode in VISUAL_MODES) mode else "detailed"; saveSettings(); tick() }
    }

    fun markTutorialSeen() { post { tutorialSeen = true; saveSettings(); tick() } }

    fun replayTutorial() { post { tutorialSeen = false; saveSettings(); tick() } }

    // ------------------------------------------------------------------ A/B comparison
    fun abCapture(slot: String) {
        post {
            val snapshot = effectiveLayers.ifEmpty {
                if (activeMode == ModeId.CUSTOM) customLayers else staticLayersFor(activeMode, effectiveRoute())
            }.map { it.copy() }
            if (slot == "A") {
                abA = snapshot
                abABypass = bypass
            } else {
                abB = snapshot
                abBBypass = bypass
            }
            saveSettings()
            val kind = if (bypass) "original (Bypass)" else "${snapshot.size} couche${if (snapshot.size > 1) "s" else ""}"
            message = "Empreinte $slot mémorisée : $kind"
            tick()
        }
    }

    fun abApply(slot: String) {
        post {
            val snapshot = if (slot == "A") abA else abB
            if (snapshot == null) {
                message = "Empreinte $slot vide"
                tick()
                return@post
            }
            customLayers = snapshot.mapIndexed { i, l ->
                l.copy(params = EffectSpecs.sanitize(l.type, l.params), mix = l.mix.coerceIn(0f, 1f), gainDb = l.gainDb.coerceIn(-24f, 12f), order = i)
            }
            automation = "NONE"
            mix.stop()
            smartDecision = null
            activeMode = ModeId.CUSTOM
            activeProfileId = null
            val replayBypass = if (slot == "A") abABypass else abBBypass
            activeProfileName = if (replayBypass) "Comparaison $slot (original)" else "Comparaison $slot"
            bypass = replayBypass
            abActiveSlot = slot
            lastStaticSig = ""
            saveSettings()
            message = if (replayBypass) "Écoute de l'empreinte $slot : original (Bypass)" else "Écoute de l'empreinte $slot"
            tick()
        }
    }

    // ------------------------------------------------------------------ studio
    /**
     * Saves the Studio session (auto-save) so the tab and the app restart find the same
     * controls. Does not touch the engine until [applyStudio] is called.
     */
    fun setStudio(next: StudioState) {
        post {
            val clean = next.sanitized()
            if (clean == studio) return@post
            studio = clean
            saveSettings()
            tick()
        }
    }

    /**
     * Applies Studio layers as CUSTOM and optionally saves them as a profile.
     * Done entirely on the control thread so the snapshot is consistent.
     */
    fun applyStudio(layers: List<LayerConfig>, saveAsName: String? = null) {
        post {
            studioWidener = false
            studioWarmth = false
            applyStudioLayersLocked(layers, saveAsName)
        }
    }

    /** Builds and applies Studio layers including the two extra Plasma Studio switches. Runs on the control thread. */
    private fun studioExtrasLayers(widener: Boolean, warmth: Boolean): List<LayerConfig> =
        com.sonicsphere.core.studio.StudioExtras.layers(widener, warmth)

    private fun applyStudioLayersLocked(layers: List<LayerConfig>, saveAsName: String?) {
        run {
            customLayers = layers.mapIndexed { i, l ->
                l.copy(params = EffectSpecs.sanitize(l.type, l.params), mix = l.mix.coerceIn(0f, 1f), gainDb = l.gainDb.coerceIn(-24f, 12f), order = i)
            }
            automation = "NONE"
            mix.stop()
            smartDecision = null
            activeMode = ModeId.CUSTOM
            activeProfileId = null
            activeProfileName = null
            bypass = false
            abActiveSlot = ""
            lastStaticSig = ""
            saveSettings()
            if (!saveAsName.isNullOrBlank()) {
                val saved = saveCurrentProfile(saveAsName.trim().take(60), "Réglage créé dans le Studio (EQ, Bass Engine, Clarté)")
                message = "Studio appliqué et enregistré : « ${saved.name} »"
            } else {
                message = "Studio appliqué (mode CUSTOM)"
            }
            tick()
        }
    }

    /** Applies a Studio snapshot plus the Widener / Warmth switches (used by the HTML Studio page). */
    fun applyStudioUi(next: StudioState, widener: Boolean, warmth: Boolean) {
        post {
            studio = next.sanitized()
            studioWidener = widener
            studioWarmth = warmth
            applyStudioLayersLocked(studio.toLayers() + studioExtrasLayers(widener, warmth), null)
        }
    }

    /** Cycles one of the 5 on-screen EQ bands (+1 dB per tap, wrapping inside -9..+9 dB). */
    fun adjustStudioEq(col: Int, deltaDb: Float) {
        val band = STUDIO_EQ_MAP.getOrNull(col) ?: return
        post {
            val bands = studio.eqBands.toMutableList()
            var v = bands.getOrElse(band) { 0f } + deltaDb
            if (v > StudioState.MAX_EQ_GAIN_DB + 0.01f) v = -StudioState.MAX_EQ_GAIN_DB
            if (v < -StudioState.MAX_EQ_GAIN_DB - 0.01f) v = StudioState.MAX_EQ_GAIN_DB
            bands[band] = v.coerceIn(-StudioState.MAX_EQ_GAIN_DB, StudioState.MAX_EQ_GAIN_DB)
            studio = studio.copy(eqBands = bands).sanitized()
            saveSettings()
            applyStudioLayersLocked(studio.toLayers() + studioExtrasLayers(studioWidener, studioWarmth), null)
        }
    }

    /** Toggles the four Studio DSP modules. "warmth" is a warm EQ tilt; the others are real DSP effects. */
    fun toggleStudioDsp(kind: String, on: Boolean) {
        post {
            if (kind == "widener") studioWidener = on
            if (kind == "warmth") studioWarmth = on
            val next = when (kind) {
                "bass" -> studio.copy(
                    bassMode = if (on) BassMode.ENHANCE else BassMode.OFF,
                    bassDepth = if (studio.bassDepth < 1f) 6f else studio.bassDepth,
                    bassIntensity = if (studio.bassIntensity < 0.1f) 0.8f else studio.bassIntensity,
                    bassHarmonics = 0.35f,
                )
                "clarity" -> studio.copy(
                    clarityMode = if (on) ClarityMode.VOCAL else ClarityMode.OFF,
                    clarityIntensity = if (studio.clarityIntensity < 0.1f) 0.7f else studio.clarityIntensity,
                )
                else -> studio
            }
            studio = next.sanitized()
            saveSettings()
            applyStudioLayersLocked(studio.toLayers() + studioExtrasLayers(studioWidener, studioWarmth), null)
        }
    }

    /** Home quick tone controls (Bass dB 0..12, Clarity 0..1, Space 0..1). */
    fun setQuickTone(bassDb: Float, clarity: Float, space: Float) {
        post {
            quickBassDb = if (bassDb.isNaN()) 0f else bassDb.coerceIn(0f, 12f)
            quickClarity = if (clarity.isNaN()) 0f else clarity.coerceIn(0f, 1f)
            quickSpace = if (space.isNaN()) 0f else space.coerceIn(0f, 1f)
            lastStaticSig = ""
            saveSettings()
            tick()
        }
    }

    /** Persisted interface preferences of the Plasma HTML screens. */
    fun setUiPref(kind: String, value: String) {
        post {
            when (kind) {
                "lang" -> uiLang = if (value in setOf("fr", "en", "es", "de")) value else "fr"
                "theme" -> uiTheme = if (value in setOf("dark", "light", "system")) value else "dark"
                "rhythm" -> rhythmSync = value == "true" || value == "1"
                "bt" -> btDetect = value == "true" || value == "1"
            }
            saveSettings()
            tick()
        }
    }

    /** Applies a preset by id (used by the HTML presets / home screens). */
    fun applyPresetById(id: String) {
        val p = profiles.value.firstOrNull { it.id == id }
        if (p == null) {
            post { message = "Profil introuvable : $id"; tick() }
        } else {
            applyProfile(p)
        }
    }

    /** Home PRESET card: cycles through the four real audio profiles. */
    fun cycleHomePreset() {
        val order = listOf("ap_music", "ap_cinema", "ap_gaming", "ap_night")
        val cur = order.indexOf(activeProfileId)
        val next = profiles.value.firstOrNull { it.id == order[(cur + 1) % order.size] }
        if (next == null) {
            post { message = "Profil audio introuvable"; tick() }
        } else {
            applyProfile(next)
        }
    }

    /**
     * "+ NEW PRESET" on the HTML Presets page: saves the current engine state. When [name] is
     * given and not blank it is used (trimmed), otherwise a unique default name is generated.
     */
    fun savePresetQuick(name: String? = null) {
        post {
            val chosen = name?.trim()?.take(60)?.ifEmpty { null }
            val finalName = chosen ?: run {
                val names = profileStore.all().map { it.name.lowercase() }.toSet()
                var n = 1
                while ("preset $n" in names) n++
                "Preset $n"
            }
            val saved = saveCurrentProfile(finalName, "Enregistré depuis la page Presets")
            message = "Profil « ${saved.name} » enregistré"
            tick()
        }
    }

    // ------------------------------------------------------------------ v0.7.2 volume + loudness

    /** Sets the independent software volume percentage (0..150; 100 = unity). */
    fun setVolumePercent(value: Int) = post {
        volumePercent = value.coerceIn(0, OutputSettings.MAX_VOLUME_PERCENT)
        engine.setVolume(volumePercent, volumeMuted)
        saveOutputLocked()
        tick()
    }

    /** Steps the software volume by [delta] percent; a positive step also leaves mute. */
    fun stepVolume(delta: Int) = post {
        val step = if (delta == 0) OutputSettings.VOLUME_STEP * (if (delta < 0) -1 else 1) else delta
        if (volumeMuted && step > 0) volumeMuted = false
        volumePercent = (volumePercent + step).coerceIn(0, OutputSettings.MAX_VOLUME_PERCENT)
        engine.setVolume(volumePercent, volumeMuted)
        saveOutputLocked()
        tick()
    }

    fun setVolumeMuted(muted: Boolean) = post {
        volumeMuted = muted
        engine.setVolume(volumePercent, volumeMuted)
        saveOutputLocked()
        tick()
    }

    fun toggleVolumeMute() = post {
        volumeMuted = !volumeMuted
        engine.setVolume(volumePercent, volumeMuted)
        saveOutputLocked()
        tick()
    }

    /** Switches the loudness normaliser mode (OFF / TRACK / SMART). */
    fun setLoudnessMode(modeKey: String) = post {
        loudnessSettings = loudnessSettings.copy(mode = LoudnessMode.fromKey(modeKey)).sanitized()
        engine.setLoudness(loudnessSettings)
        saveOutputLocked()
        tick()
    }

    /** Replaces all loudness settings at once (advanced panel). Values are sanitized. */
    fun setLoudnessSettings(settings: LoudnessSettings) = post {
        loudnessSettings = settings.sanitized()
        engine.setLoudness(loudnessSettings)
        saveOutputLocked()
        tick()
    }

    fun setLoudnessTarget(lufs: Float) = setLoudnessSettings(loudnessSettings.copy(targetLufs = lufs))

    fun setLoudnessIntensity(value: Float) = setLoudnessSettings(loudnessSettings.copy(intensity = value))

    fun setLoudnessTransition(ms: Int) = setLoudnessSettings(loudnessSettings.copy(transitionMs = ms))

    fun setLoudnessPeakProtection(enabled: Boolean) = setLoudnessSettings(loudnessSettings.copy(peakProtection = enabled))

    fun setLoudnessMaxBoost(db: Float) = setLoudnessSettings(loudnessSettings.copy(maxBoostDb = db))

    fun setLoudnessMaxCut(db: Float) = setLoudnessSettings(loudnessSettings.copy(maxCutDb = db))

    /** True while the visualiser screen is visible: skips FFT/waveform work otherwise. */
    fun setVisualizerActive(active: Boolean) {
        engine.visualizerActive = active
    }

    // ------------------------------------------------------------------ reset settings
    fun resetSettings() {
        post {
            masterIntensity = 1f
            masterGainDb = 0f
            bypass = false
            energyMode = false
            outputOverride = null
            preferLowLatency = true
            headEnabled = false
            headMethod = HeadTrackingMethod.SIMULATED
            headSensitivity = 1f
            headProcessor.sensitivity = 1f
            accentKey = "azure"
            defaultVisualizer = "sonic_core"
            visualMode = "detailed"
            testToneHz = 440f
            studio = StudioState()
            studioWidener = false
            studioWarmth = false
            quickBassDb = 0f
            quickClarity = 0f
            quickSpace = 0f
            uiLang = "fr"
            uiTheme = "dark"
            rhythmSync = true
            btDetect = true
            volumePercent = 100
            volumeMuted = false
            loudnessSettings = LoudnessSettings()
            applyOutputToEngineLocked()
            applyHeadTrackingLocked()
            saveSettings()
            lastStaticSig = ""
            message = "Paramètres réinitialisés (profils conservés)"
            tick()
        }
    }

    // ------------------------------------------------------------------ diagnostics
    fun diagnostics(): DiagnosticsInfo {
        val s = _state.value
        return DiagnosticsInfo(
            androidSdk = android.os.Build.VERSION.SDK_INT,
            device = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
            sampleRate = SAMPLE_RATE,
            blockFrames = BLOCK_FRAMES,
            audioTrackFormat = trackFormatLabel,
            outputRoute = s.output.route,
            outputLabel = s.output.label,
            estimatedLatencyMs = s.output.estimatedLatencyMs,
            cpuPercent = s.cpuPercent,
            avgBlockMs = s.avgBlockMs,
            blocksRendered = telemetry.blocks,
            activeEffects = s.layers.filter { it.enabled && it.mix > 0.001f }.map { it.type }.distinct(),
            serviceRunning = serviceRunning,
            playing = playing,
            captureStatus = captureStatus,
            captureMessage = captureMessage,
            conflicts = s.conflicts,
            lowLatencyRequested = preferLowLatency,
            lowLatencyGranted = trackLowLatencyGranted,
        )
    }

    // ------------------------------------------------------------------ visualizer helpers (thread-safe reads)
    /** Snapshot of external capture telemetry (never audio data). */
    fun captureTelemetry(): CaptureTelemetry = capture?.telemetry ?: lastCaptureTelemetry

    private fun recordAudioGranted(): Boolean =
        appContext.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Pure inputs of the nine-step capture diagnostic. */
    fun captureDiagInput(nowMs: Long = SystemClock.elapsedRealtime()): CaptureDiagInput {
        val t = captureTelemetry()
        val inCapturePath = sourceKindVolatile == SourceKind.EXTERNAL_CAPTURE && playing
        return CaptureDiagInput(
            nowMs = nowMs,
            requested = captureRequested,
            recordAudioGranted = recordAudioGranted(),
            consentGranted = captureConsentGranted,
            serviceForeground = captureServiceForeground,
            serviceError = captureServiceError,
            recordInitialized = t.recording || t.firstFrameAtMs > 0L || captureStatus == CaptureStatus.ACTIVE,
            recordInitError = captureRecordInitError,
            recordActive = captureStatus == CaptureStatus.ACTIVE && t.recording,
            recordError = t.lastError,
            sessionStartedAtMs = captureStartMs,
            capturedFrames = t.capturedFrames,
            lastFrameAtMs = t.lastFrameAtMs,
            rmsDb = t.rmsDb,
            peak = t.peak,
            nonSilentFrames = t.nonSilentFrames,
            framesConsumed = t.framesConsumed,
            lastConsumedAtMs = t.lastConsumedAtMs,
            lastDspRenderAtMs = if (inCapturePath) lastCaptureDspRenderAtMs else 0L,
            dspOutputPeak = captureDspPeak,
            lastOutputWriteAtMs = if (inCapturePath) lastCaptureOutputWriteAtMs else 0L,
            outputTrackReady = inCapturePath,
            error = captureStatus == CaptureStatus.ERROR || captureStatus == CaptureStatus.NEEDS_PERMISSION || captureStatus == CaptureStatus.UNSUPPORTED,
            unsupported = captureStatus == CaptureStatus.UNSUPPORTED,
            interrupted = captureInterrupted,
            activePlayback = playbackMonitor.snapshot(),
        )
    }

    /** Nine-step diagnostic (consent → service → AudioRecord → PCM → signal → DSP → output). */
    fun captureDiagnostics(): CaptureDiagnostics = CaptureDiagnosticsEngine.assess(captureDiagInput())

    /** Current anonymous playback activity detected by the platform (never app names). */
    fun playbackActivity() = playbackMonitor.snapshot()

    /** Technical journal of the current/last capture session (no audio content). */
    fun captureLog(): List<String> = CaptureJournal.snapshot()

    /**
     * Pure snapshot of the external pipeline, read by the UI and the state machine.
     * framesConsumed is incremented only inside ExternalCapture.read(), which the playback
     * thread calls only when sourceKind == EXTERNAL_CAPTURE: it therefore proves the DSP path
     * is really fed, not just that AudioRecord started.
     */
    fun captureSnapshot(nowMs: Long = SystemClock.elapsedRealtime()): CaptureSnapshot {
        val t = captureTelemetry()
        return CaptureSnapshot(
            sessionStarted = captureStatus == CaptureStatus.ACTIVE,
            error = captureStatus == CaptureStatus.ERROR || (captureStatus == CaptureStatus.STOPPED && t.lastFrameAtMs > 0L && sourceKind != SourceKind.DEMO_SYNTH && !playing),
            unsupported = captureStatus == CaptureStatus.UNSUPPORTED,
            framesReceived = t.capturedFrames,
            lastFrameAtMs = t.lastFrameAtMs,
            framesConsumed = t.framesConsumed,
            lastConsumedAtMs = t.lastConsumedAtMs,
            nowMs = nowMs,
            rmsDb = t.rmsDb,
        )
    }

    /** Current real capture stage (never a cosmetic "active" flag). */
    fun captureStage(): CaptureStage = CaptureReliability.evaluate(captureSnapshot())
    fun copySpectrum(dest: FloatArray) = engine.copySpectrum(dest)
    fun copyWaveform(dest: FloatArray) = engine.copyWaveform(dest)
    fun copySources(dest: Array<LayerVis>): Int = engine.copySources(dest)
    val spectrumSeq: Long get() = engine.spectrumSeq
    val waveSeq: Long get() = engine.waveSeq

    // ------------------------------------------------------------------ service callbacks
    fun onServiceCreated() {
        serviceRunning = true
    }

    fun onServiceDestroyed() {
        // Stop playback on the control thread: joining the audio thread must not block the main thread.
        post {
            serviceRunning = false
            if (playing) {
                playing = false
                stopPlaybackThread()
                abandonAudioFocus()
                tick()
            }
        }
    }

    /** Service calls this after startForeground() with mediaProjection type. */
    fun onCaptureServiceReady(resultCode: Int, data: Intent) = beginCaptureInternal(resultCode, data)

    /** Service calls this when Android refused the capture foreground service or its consent data. */
    fun onCaptureServiceRefused(reason: String = "") {
        captureServiceForeground = false
        captureServiceError = reason.ifBlank { "Android a refusé de démarrer le service de capture (type mediaProjection)." }
        captureStatus = CaptureStatus.ERROR
        captureMessage = "Android a refusé de démarrer le service de capture : ${captureServiceError.take(140)}"
        CaptureJournal.add("Hub", "service refusé : $captureServiceError")
        post { tick() }
    }

    // ------------------------------------------------------------------ audio focus
    private fun requestAudioFocus() {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { change ->
                    // During external capture Sonic Sphere must never react to focus changes: the
                    // captured app legitimately owns the focus and any pause here would stop the DSP.
                    if (sourceKindVolatile == SourceKind.EXTERNAL_CAPTURE) return@setOnAudioFocusChangeListener
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        post {
                            if (playing && sourceKindVolatile != SourceKind.EXTERNAL_CAPTURE) {
                                playing = false
                                stopPlaybackThread()
                                message = "Lecture mise en pause (focus audio perdu)"
                                tick()
                            }
                        }
                    }
                }
                .build()
            audioFocusRequest = req
            audioManager.requestAudioFocus(req)
        } catch (t: Throwable) {
            Log.w(TAG, "audio focus request failed", t)
        }
    }

    private fun abandonAudioFocus() {
        try { audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) } } catch (_: Throwable) {}
        audioFocusRequest = null
    }

    // ------------------------------------------------------------------ playback thread lifecycle
    private fun startPlaybackThread() {
        if (playback?.isAlive == true) return
        val t = PlaybackThread()
        playback = t
        t.start()
    }

    private fun stopPlaybackThread() {
        val t = playback
        playback = null
        if (t != null) {
            t.running = false
            t.interrupt()
            try { t.join(1200) } catch (_: InterruptedException) {}
        }
    }

    /**
     * Audio thread: pulls from the active source, analyzes pre-DSP input for
     * SMART, renders through [EngineCore] and writes to [AudioTrack].
     */
    private inner class PlaybackThread : Thread("sonic-playback") {
        @Volatile var running = true
        private var source: SignalSource? = null

        override fun run() {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val inL = FloatArray(BLOCK_FRAMES)
            val inR = FloatArray(BLOCK_FRAMES)
            val outL = FloatArray(BLOCK_FRAMES)
            val outR = FloatArray(BLOCK_FRAMES)
            val pcm = ShortArray(BLOCK_FRAMES * 2)

            val first = createTrack()
            if (first == null) {
                post {
                    playing = false
                    abandonAudioFocus()
                    message = "Impossible d'ouvrir la sortie audio."
                    tick()
                }
                return
            }
            var t: TrackHandle = first
            try { t.track.play() } catch (e: Throwable) {
                Log.e(TAG, "AudioTrack.play failed", e)
            }

            while (running) {
                pendingSource?.let { source = it; pendingSource = null }

                // 1. Input ------------------------------------------------------
                if (sourceKindVolatile == SourceKind.EXTERNAL_CAPTURE) {
                    val cap = capture
                    if (cap != null && cap.isActive) {
                        cap.read(inL, inR, BLOCK_FRAMES)
                    } else {
                        java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f)
                    }
                } else {
                    val s = source
                    if (s != null) {
                        try { s.read(inL, inR, BLOCK_FRAMES) } catch (e: Throwable) {
                            java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f)
                        }
                    } else {
                        java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f)
                    }
                }

                val capturePath = sourceKindVolatile == SourceKind.EXTERNAL_CAPTURE

                // 2. Signal analysis of the pre-DSP signal (always on: real tempo, onsets and SMART) --
                try { smart.analyze(inL, inR, BLOCK_FRAMES) } catch (_: Throwable) {}

                // 3. DSP ---------------------------------------------------------
                try {
                    engine.render(inL, inR, outL, outR, BLOCK_FRAMES)
                } catch (e: Throwable) {
                    Log.e(TAG, "DSP render failed", e)
                    post {
                        if (playing) {
                            playing = false
                            abandonAudioFocus()
                            message = "Erreur interne du moteur audio : lecture arrêtée."
                            tick()
                        }
                    }
                    break
                }

                if (capturePath) {
                    // Real DSP-render proof for step 8 (timestamps only, never audio content).
                    var pk = 0f
                    for (i in 0 until BLOCK_FRAMES) {
                        val a = max(kotlin.math.abs(outL[i]), kotlin.math.abs(outR[i]))
                        if (a > pk) pk = a
                    }
                    captureDspPeak = pk
                    lastCaptureDspRenderAtMs = SystemClock.elapsedRealtime()
                }

                // 4. Output ------------------------------------------------------
                try {
                    val written = t.write(outL, outR, BLOCK_FRAMES, pcm)
                    if (written >= 0 && capturePath) lastCaptureOutputWriteAtMs = SystemClock.elapsedRealtime()
                    if (written < 0 && running) {
                        // Track error (e.g. device removed): rebuild once.
                        Log.w(TAG, "AudioTrack.write error $written, rebuilding track")
                        t.releaseQuietly()
                        val nt = createTrack()
                        if (nt != null) {
                            t = nt
                            try { nt.track.play() } catch (_: Throwable) {}
                        } else {
                            Thread.sleep(50)
                        }
                    }
                } catch (e: Throwable) {
                    if (running) Log.w(TAG, "AudioTrack.write threw", e)
                }
            }
            t.releaseQuietly()
        }

        private fun createTrack(): TrackHandle? {
            val sampleRate = SAMPLE_RATE
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
                .build()
            // Try PCM float first, fall back to PCM 16 bits.
            for (encoding in intArrayOf(AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_16BIT)) {
                try {
                    val minBytes = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_STEREO, encoding)
                    if (minBytes <= 0) continue
                    val bps = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                    val framesTarget = max(minBytes / (2 * bps), BLOCK_FRAMES * 2)
                    val bufferBytes = framesTarget * 2 * bps
                    val builder = AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(encoding)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                .build()
                        )
                        .setBufferSizeInBytes(bufferBytes)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                    if (preferLowLatency) builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    val tr = builder.build()
                    if (tr.state != AudioTrack.STATE_INITIALIZED) {
                        tr.release()
                        continue
                    }
                    trackFormatLabel = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) "PCM flottant 32 bits" else "PCM 16 bits"
                    trackBufferFrames = framesTarget
                    // Estimated output latency: AudioTrack buffer duration (not an end-to-end measurement).
                    trackLatencyMs = framesTarget.toFloat() / sampleRate * 1000f
                    trackLowLatencyGranted = try {
                        preferLowLatency && tr.performanceMode == AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
                    } catch (_: Throwable) { false }
                    return TrackHandle(tr, encoding)
                } catch (t: Throwable) {
                    Log.w(TAG, "createTrack failed for encoding $encoding", t)
                }
            }
            return null
        }
    }

    /** Wraps an [AudioTrack] and converts float stereo blocks to its encoding. */
    private class TrackHandle(val track: AudioTrack, val encoding: Int) {
        fun write(outL: FloatArray, outR: FloatArray, frames: Int, pcm: ShortArray): Int {
            return if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
                track.write(outL, 0, frames, AudioTrack.WRITE_BLOCKING)
            } else {
                for (i in 0 until frames) {
                    val l = (outL[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    val r = (outR[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    pcm[i * 2] = l
                    pcm[i * 2 + 1] = r
                }
                track.write(pcm, 0, frames * 2, AudioTrack.WRITE_BLOCKING)
            }
        }

        fun releaseQuietly() {
            try { track.pause(); track.flush(); track.release() } catch (_: Throwable) {}
        }
    }
}

/** Requests an immediate refresh of every Sonic Sphere widget (debounced by the provider). */
object SonicWidgetRefresh {
    fun request(context: Context) {
        try {
            val intent = Intent("com.sonicsphere.action.REFRESH_WIDGETS").setPackage(context.packageName)
            context.sendBroadcast(intent)
        } catch (_: Throwable) {}
    }
}
