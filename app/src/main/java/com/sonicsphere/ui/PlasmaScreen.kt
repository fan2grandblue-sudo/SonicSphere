package com.sonicsphere.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.LoudnessSettings
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.ModeMeta
import com.sonicsphere.core.navigation.NavigationHistory
import com.sonicsphere.core.smart.SmartPersonality
import com.sonicsphere.core.profiles.Profile
import com.sonicsphere.core.studio.BassMode
import com.sonicsphere.core.studio.ClarityMode
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure mapping between the HTML controls (Plasma pages) and the native engine.
 * Kept free of Android types so it is unit-testable on the JVM.
 */
private val NavigationHistorySaver = listSaver<NavigationHistory, String>(
    save = { it.snapshot() },
    restore = { NavigationHistory.restore(it) },
)

object PlasmaControl {

    /** Maps a mode code or label used in the HTML (3D / 4D / 8D / 16D / 360) to a real engine mode. */
    fun modeForCode(code: String): ModeId? = when (code.trim().lowercase()) {
        "3d", "3d spatial" -> ModeId.SPATIAL_3D
        "4d", "4d motion" -> ModeId.MOTION_4D
        "8d", "8d orbit" -> ModeId.ORBIT_8D
        "16d", "16d multilayer" -> ModeId.MULTILAYER_16D
        "360", "360 field", "immersive 360" -> ModeId.IMMERSIVE_360
        else -> null
    }

    /** Maps a built-in preset card name (or raw id) to the real built-in audio profile id. */
    fun presetIdFor(label: String): String? = when (label.trim().lowercase()) {
        "music", "ap_music" -> "ap_music"
        "cinema", "ap_cinema" -> "ap_cinema"
        "gaming", "ap_gaming" -> "ap_gaming"
        "night", "ap_night" -> "ap_night"
        else -> null
    }

    /**
     * Maps a visualizer button label/style OR an engine visualizer key to the real engine key.
     * v0.7.4 fix: bridge.js sends engine keys (sonic_core, spectrum, orbital); before this fix
     * they were rejected, so Harmonic Plasma, Radial Spectrum and Sonar Rings never changed.
     */
    fun visualKey(style: String): String? = when (style.trim().lowercase()) {
        "plasma", "sonic_core" -> "sonic_core"
        "particles" -> "particles"
        "bars", "spectrum" -> "spectrum"
        "rings", "orbital" -> "orbital"
        "waveform" -> "waveform"
        "neural" -> "neural"
        else -> null
    }

    /** Resolves a modal mode id (enum name sent by the HTML Modes page) to its real mode. */
    fun modeIdFor(name: String): ModeId? = ModeId.entries.firstOrNull { it.name == name.trim() }

    /** Resolves an intelligence mode id or label (BALANCED / IMMERSIVE / « SMART Balanced »…) to a personality. */
    fun personalityFor(name: String): SmartPersonality? = when (name.trim().lowercase()) {
        "balanced", "smart balanced" -> SmartPersonality.BALANCED
        "immersive", "smart immersive" -> SmartPersonality.IMMERSIVE
        else -> null
    }

    /**
     * Resolves a clicked href / file URL to one of the 7 supplied Plasma pages.
     * Returns null for anything else (missing page or external link): the caller reports it and never navigates.
     */
    fun pageForUrl(url: String): String? {
        val cleaned = url.substringBefore('#').substringBefore('?').trim()
        val scheme = cleaned.substringBefore(':', "").lowercase()
        if (scheme !in setOf("", "file", "about")) return null
        val base = cleaned.substringAfterLast('/').substringAfterLast('\\').lowercase()
        return when (base) {
            "home.html", "index.html", "anim_2_orbe_ondes_plasma (1).html", "sonicplasmawave.html", "sonicspherehome.html" -> "home"
            "modes.html", "plasmamodes.html" -> "modes"
            "studio.html", "plasmastudio.html" -> "studio"
            "presets.html", "plasmapresets.html" -> "presets"
            "smart.html", "plasma_smart.html" -> "smart"
            "visualizer.html", "plasmavisualizer.html" -> "visualizer"
            "settings.html", "plasmasettings.html" -> "settings"
            "widget.html", "sonic_sphere_widget_android_4x2.html" -> "widget"
            else -> null
        }
    }

    /** v0.20: maps a SMART Immersive style sent by the bridge to its engine enum. */
    fun styleForName(name: String): AtmosphereStyle? = when (name.trim().uppercase()) {
        "DIRECTOR", "CINEMATIC", "DREAMSCAPE" -> AtmosphereStyle.entries.firstOrNull { it.name == name.trim().uppercase() }
        else -> null
    }

    /** Column 0..4 of the Studio 5-band EQ → index in the 10-band Studio EQ. */
    fun studioBandForColumn(col: Int): Int? = EngineHub.STUDIO_EQ_MAP.getOrNull(col)

    /** Next value of the home BASS quick control (0..12 dB in 2 dB steps, wrapping). */
    fun nextBassDb(current: Float): Float {
        val next = (Math.round(current / 2f) * 2) + 2
        return if (next > 12) 0f else next.toFloat()
    }

    /** Next value of the home CLARITY / SPACE quick control (0..1 in 0.1 steps, wrapping). */
    fun nextUnit(current: Float): Float {
        val step = (Math.round(current.coerceIn(0f, 1f) * 10f) + 1) % 11
        return step / 10f
    }

    /** Applies one bridge action to the hub (thread-safe: hub methods post to its control thread). */
    fun handle(hub: EngineHub, kind: String, arg: String) {
        val s = hub.state.value
        when (kind) {
            "power" -> if (arg == "on") { hub.play(); hub.setBypass(false) } else hub.setBypass(true)
            "mode" -> modeForCode(arg)?.let { hub.selectMode(it) }
            "modeId" -> modeIdFor(arg)?.let { hub.selectMode(it) }
            "masterIntensity" -> hub.setMasterIntensity((arg.toFloatOrNull() ?: 100f) / 100f)
            "mix" -> if (arg == "on") hub.startMix() else hub.stopMix()
            "bass" -> hub.setQuickTone((arg.toFloatOrNull() ?: 0f).coerceIn(0f, 12f), s.quickClarity, s.quickSpace)
            "clarity" -> hub.setQuickTone(s.quickBassDb, (arg.toFloatOrNull() ?: 0f).coerceIn(0f, 1f), s.quickSpace)
            "space" -> hub.setQuickTone(s.quickBassDb, s.quickClarity, (arg.toFloatOrNull() ?: 0f).coerceIn(0f, 1f))
            "preset" -> presetIdFor(arg)?.let { hub.applyPresetById(it) }
            "presetById" -> if (arg.isNotBlank()) hub.applyPresetById(arg)
            "presetCycle" -> hub.cycleHomePreset()
            "smart" -> if (arg == "on") hub.startSmart() else hub.stopSmart()
            "smartPersonality" -> personalityFor(arg)?.let { hub.setSmartPersonality(it.name) }
            // v0.20 SMART Immersive 2.0: style selection and explicit activation are separate.
            "smartStyle" -> styleForName(arg)?.let { hub.selectAtmosphereStyle(it) }
            "smartImmersive" -> hub.toggleSmartImmersive()
            "bypass" -> hub.setBypass(arg == "on")
            "eqBand" -> {
                val parts = arg.split(":")
                val col = parts.getOrNull(0)?.toIntOrNull() ?: -1
                val delta = parts.getOrNull(1)?.toFloatOrNull() ?: 1f
                hub.adjustStudioEq(col, delta)
            }
            "dsp" -> {
                val parts = arg.split(":")
                val which = parts.getOrNull(0) ?: ""
                if (which in setOf("bass", "clarity", "widener", "warmth")) hub.toggleStudioDsp(which, parts.getOrNull(1) == "on")
            }
            "visual" -> visualKey(arg)?.let { hub.setDefaultVisualizer(it) }
            "lang" -> if (arg in setOf("fr", "en", "es", "de")) hub.setUiPref("lang", arg)
            "theme" -> if (arg in setOf("dark", "light", "system")) hub.setUiPref("theme", arg)
            "rhythm" -> hub.setUiPref("rhythm", arg)
            "bt" -> hub.setUiPref("bt", arg)
            "color" -> if (arg in setOf("azure", "nebula", "cyan", "ember")) hub.setAccent(arg)
            "savePreset" -> hub.savePresetQuick()
            "savePresetNamed" -> hub.savePresetQuick(arg)
            "renamePreset" -> {
                val parts = arg.split("|", limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) hub.renameProfile(parts[0], parts[1])
            }
            "deletePreset" -> if (arg.isNotBlank()) hub.deleteProfile(arg)
            "duplicatePreset" -> if (arg.isNotBlank()) hub.duplicateProfile(arg)
            "updatePreset" -> if (arg.isNotBlank()) hub.updateProfileFromCurrent(arg)
            "resetPreset" -> if (arg.isNotBlank()) hub.resetProfile(arg)
            "overlay" -> hub.setOverlayEnabled(arg == "on")
            "overlayPermission" -> hub.openOverlayPermissionSettings()
            // v0.5 local music mini-player (bridge.js, home.html)
            "musicPlayPause" -> hub.musicPlayPause()
            "musicNext" -> hub.musicNext()
            "musicPrev" -> hub.musicPrev()
            "musicSeek" -> hub.musicSeekFraction(arg.toFloatOrNull() ?: 0f)
            "musicRepeat" -> hub.musicCycleRepeat()
            "musicShuffle" -> hub.musicCycleShuffle()
            "musicLoudness" -> hub.musicToggleLoudnessMatch()
            // v0.7.2 independent software volume + loudness normalisation
            "volume" -> hub.setVolumePercent(arg.toIntOrNull() ?: 100)
            "volumeStep" -> hub.stepVolume(arg.toIntOrNull() ?: 5)
            "volumeMute" -> hub.setVolumeMuted(arg == "on")
            "normMode" -> hub.setLoudnessMode(arg)
            "normTarget" -> hub.setLoudnessTarget(arg.toFloatOrNull() ?: LoudnessSettings.DEFAULT_TARGET_LUFS)
            "normIntensity" -> hub.setLoudnessIntensity((arg.toFloatOrNull() ?: 1f).coerceIn(0f, 1f))
            "normTransition" -> hub.setLoudnessTransition(arg.toIntOrNull() ?: LoudnessSettings.DEFAULT_TRANSITION_MS)
            "normPeak" -> hub.setLoudnessPeakProtection(arg == "on")
            "normBoost" -> hub.setLoudnessMaxBoost(arg.toFloatOrNull() ?: LoudnessSettings.DEFAULT_MAX_BOOST_DB)
            "normCut" -> hub.setLoudnessMaxCut(arg.toFloatOrNull() ?: LoudnessSettings.DEFAULT_MAX_CUT_DB)
        }
    }
}

/** Builds the JSON pushed to window.Sonic.applyState (real engine state, no invented values). */
fun buildPlasmaStateJson(state: HubState, profiles: List<Profile>): String {
    val o = JSONObject()
    o.put("playing", state.playing)
    o.put("bypass", state.bypass)
    o.put("accent", state.accentKey)
    // Effective mode: during SMART the highlighted mode card must follow the profile SMART really
    // applies; during MIX no static mode card is active.
    val effectiveMode = when (state.automation) {
        "SMART" -> state.smartDecision?.profile ?: state.activeMode
        "MIX" -> null
        else -> state.activeMode
    }
    o.put("mode", effectiveMode?.name ?: "MIX")
    o.put("modeName", state.activeModeName)
    o.put("profileId", state.activeProfileId ?: JSONObject.NULL)
    o.put("profileName", state.activeProfileName ?: JSONObject.NULL)
    val homeNames = mapOf("ap_music" to "Music", "ap_cinema" to "Cinema", "ap_gaming" to "Gaming", "ap_night" to "Night")
    val id = state.activeProfileId
    val label = when {
        state.automation == "SMART" -> "SMART"
        state.automation == "MIX" -> "MIX"
        id != null && homeNames.containsKey(id) -> homeNames[id]
        id != null -> profiles.firstOrNull { it.id == id }?.name ?: "Custom"
        state.activeMode == ModeId.ORIGINAL -> "Original"
        else -> state.activeModeName
    }
    o.put("presetLabel", label)
    o.put("smart", state.automation == "SMART")
    o.put("smartDecision", state.smartDecision?.reason ?: "")
    o.put("quickBass", state.quickBassDb.toDouble())
    o.put("quickClarity", state.quickClarity.toDouble())
    o.put("quickSpace", state.quickSpace.toDouble())
    o.put("layersCount", state.layers.size)
    o.put("visual", state.defaultVisualizer)
    val eq = JSONArray()
    for (i in EngineHub.STUDIO_EQ_MAP) eq.put(state.studio.eqBands.getOrElse(i) { 0f }.toDouble())
    o.put("studioEq", eq)
    o.put("bassOn", state.studio.bassMode != BassMode.OFF)
    o.put("clarityOn", state.studio.clarityMode != ClarityMode.OFF)
    o.put("widener", state.studioWidener)
    o.put("warmth", state.studioWarmth)
    o.put("uiLang", state.uiLang)
    o.put("uiTheme", state.uiTheme)
    o.put("rhythmSync", state.rhythmSync)
    o.put("btDetect", state.btDetect)
    o.put("tempoBpm", state.tempoBpm.toDouble())
    o.put("tempoConfidence", state.tempoConfidence.toDouble())
    val custom = JSONArray()
    for (p in profiles) {
        if (p.builtIn) continue
        val c = JSONObject()
        c.put("id", p.id)
        c.put("name", p.name)
        c.put("description", p.description)
        val detail = buildString {
            append(p.modeId.name.lowercase().replace('_', ' '))
            if (p.layers.isNotEmpty()) append(" · ").append(p.layers.size).append(if (p.layers.size > 1) " couches" else " couche")
        }
        c.put("detail", detail)
        custom.put(c)
    }
    o.put("customPresets", custom)
    // Built-in audio presets (protected: can be loaded and duplicated, never renamed/deleted).
    val builtIns = JSONArray()
    for (p in profiles) {
        if (!p.builtIn || !p.id.startsWith("ap_")) continue
        val b = JSONObject()
        b.put("id", p.id)
        b.put("name", p.name)
        b.put("description", p.description)
        builtIns.put(b)
    }
    o.put("builtInPresets", builtIns)
    // Complete catalogue of modes, ordered by V0.8 family then specification number.
    val modesArr = JSONArray()
    for (spec in ModeMeta.ordered(com.sonicsphere.core.modes.Modes.all)) {
        val m = JSONObject()
        m.put("id", spec.id.name)
        m.put("name", spec.name)
        m.put("category", spec.category.label)
        m.put("family", spec.family.label)
        m.put("guideNumber", spec.guideNumber ?: JSONObject.NULL)
        m.put("tagline", spec.tagline)
        m.put("description", spec.description)
        m.put("howItWorks", spec.howItWorks)
        m.put("limits", spec.limits)
        m.put("useCases", spec.useCases)
        m.put("voiceHandling", spec.voiceHandling)
        m.put("dynamicBehavior", spec.dynamicBehavior)
        m.put("disclaimer", spec.disclaimer ?: JSONObject.NULL)
        m.put("bypass", spec.bypass)
        modesArr.put(m)
    }
    o.put("modes", modesArr)
    // The two intelligence modes (#23 SMART Balanced, #24 SMART Immersive).
    val intelArr = JSONArray()
    for (im in ModeMeta.intelligence) {
        val m = JSONObject()
        m.put("id", im.id)
        m.put("number", im.number)
        m.put("name", im.name)
        m.put("tagline", im.tagline)
        m.put("description", im.description)
        m.put("howItWorks", im.howItWorks)
        m.put("limits", im.limits)
        m.put("useCases", im.useCases)
        intelArr.put(m)
    }
    o.put("intelligenceModes", intelArr)
    // v0.8 Music Director: personality, estimated section, trajectory and memory indicators.
    o.put("smartPersonality", state.smartConfig.personality.name)
    o.put("smartPersonalityLabel", state.smartConfig.personality.label)
    // v0.20 SMART Immersive 2.0: selected / active / applied / engine / rendered diagnostics.
    val ad = state.atmosphereDiag
    o.put("smartAtmoEnabled", state.smartConfig.atmosphereEnabled)
    o.put("smartAtmoSelectedStyle", state.smartConfig.atmosphereStyle.name)
    o.put("smartAtmoAppliedStyle", ad.appliedStyle?.name ?: "")
    o.put("smartAtmoEngineStyle", ad.engineStyle?.name ?: "")
    o.put("smartAtmoRequestedActive", ad.requestedActive)
    o.put("smartAtmoBusEnabled", ad.busEnabled)
    o.put("smartAtmoBusActive", ad.busActive)
    o.put("smartAtmoPhase", ad.phase)
    o.put("smartAtmoNoOp", ad.noOp)
    o.put("smartAtmoAppliedToAudio", ad.appliedToAudio)
    o.put("smartAtmoSource", ad.analysisSource)
    o.put("smartAtmoConfidence", ad.analysisConfidence.toDouble())
    o.put("smartAtmoFallback", ad.usesLocalFallback)
    o.put("smartAtmoJustification", ad.justification)
    o.put("smartAtmoSection", ad.section)
    o.put("smartAtmoDetectedEvent", ad.detectedEvent)
    o.put("smartAtmoSelectedEvent", ad.selectedEvent)
    o.put("smartAtmoRenderedEvent", ad.renderedEvent)
    o.put("smartAtmoSelectedTextures", ad.selectedTextures.joinToString(" · "))
    o.put("smartAtmoRenderedTextures", ad.renderedTextures.joinToString(" · "))
    o.put("smartAtmoRequestedGains", ad.requestedLayerGains)
    o.put("smartAtmoRenderedGains", ad.renderedLayerGains)
    o.put("smartAtmoBedRmsDb", ad.bedRmsDb.toDouble())
    o.put("smartAtmoBedPeak", ad.bedPeak.toDouble())
    o.put("smartAtmoMusicPeak", ad.musicPeak.toDouble())
    o.put("smartAtmoOutputPeak", ad.outputPeak.toDouble())
    o.put("smartAtmoHeadroomDb", ad.headroomDb.toDouble())
    o.put("smartAtmoLimiterActivityPct", ad.limiterActivityPct.toDouble())
    o.put("smartAtmoLimiterGrDb", ad.limiterGrDb.toDouble())
    o.put("smartAtmoDuckDb", ad.musicDuckDb.toDouble())
    o.put("smartAtmoEventsPlayed", ad.eventsPlayed)
    o.put("smartAtmoEventsCompleted", ad.eventsCompleted)
    o.put("smartAtmoActiveBlocks", ad.activeBlocks)
    o.put("smartAtmoLastActivityAgeMs", ad.lastActivityAgeMs)
    // v0.23: Cinematic stage bus (event-driven staging through the spatial engine).
    o.put("smartStageMode", ad.stageMode)
    o.put("smartStageDetectedEvent", ad.stageDetectedEvent)
    o.put("smartStageEventConfidence", ad.stageEventConfidence.toDouble())
    o.put("smartStageEventLatencyMs", ad.stageEventLatencyMs)
    o.put("smartStageEventReason", ad.stageEventReason)
    o.put("smartStageScene", ad.stageScene)
    o.put("smartStageSceneRemainingSec", ad.stageSceneRemainingSec)
    o.put("smartStageRest", ad.stageRest)
    o.put("smartStageRestRemainingSec", ad.stageRestRemainingSec)
    o.put("smartStageNoOp", ad.stageNoOp)
    o.put("smartStageReason", ad.stageReason)
    o.put("smartStageSoundSelected", ad.stageSoundSelected)
    o.put("smartStageMovementSelected", ad.stageMovementSelected)
    o.put("smartStageSoundFamily", ad.stageSoundFamily)
    o.put("smartStageSoundRendered", ad.stageSoundRendered)
    o.put("smartStageMovementRendered", ad.stageMovementRendered)
    o.put("smartStageBusEnabled", ad.stageBusEnabled)
    o.put("smartStageBusActive", ad.stageBusActive)
    o.put("smartStageBedRmsDb", ad.stageBedRmsDb.toDouble())
    o.put("smartStageBedPeak", ad.stageBedPeak.toDouble())
    o.put("smartStageCuesPlayed", ad.stageCuesPlayed)
    o.put("smartStageCuesCompleted", ad.stageCuesCompleted)
    o.put("smartStageCuesDropped", ad.stageCuesDropped)
    // v0.24: musical profile, contextual selection, real spatial gain and measured spatial energy.
    o.put("smartStageProfile", ad.stageProfile)
    o.put("smartStageProfileConfidence", ad.stageProfileConfidence.toDouble())
    o.put("smartStageProfileReason", ad.stageProfileReason)
    o.put("smartStageContext", ad.stageContext)
    o.put("smartStageVoicePresent", ad.stageVoicePresent)
    o.put("smartStageBassHeavy", ad.stageBassHeavy)
    o.put("smartStageSoundCompatibility", ad.stageSoundCompatibility.toDouble())
    o.put("smartStageSoundReason", ad.stageSoundReason)
    o.put("smartStageRefusalReason", ad.stageRefusalReason)
    o.put("smartStageRefusalsTotal", ad.stageRefusalsTotal)
    o.put("smartStageSpatialGainRequested", ad.stageSpatialGainRequested.toDouble())
    o.put("smartStageSpatialGainApplied", ad.stageSpatialGainApplied.toDouble())
    o.put("smartStageSpatialEnergyPct", ad.stageSpatialEnergyPct.toDouble())
    o.put("smartStagePanSwing", ad.stagePanSwing.toDouble())
    o.put("smartStageExcursion", ad.stageExcursion.toDouble())
    o.put("smartStageMaxIldDb", ad.stageMaxIldDb.toDouble())
    o.put("smartStageBalanceDb", ad.stageBalanceDb.toDouble())
    o.put("smartStageOutputLevelDb", ad.stageOutputLevelDb.toDouble())
    o.put("smartStageSpatialEngine", ad.stageSpatialEngine)
    // v0.25: music-spatial identities (music itself processed, no added sound).
    o.put("smartV025Path", ad.v025Path)
    o.put("smartV025Moment", ad.v025Moment)
    o.put("smartV025MomentConfidence", ad.v025MomentConfidence.toDouble())
    o.put("smartV025Section", ad.v025Section)
    o.put("smartV025Movement", ad.v025Movement)
    o.put("smartV025Reason", ad.v025DirectiveReason)
    o.put("smartV025Active", ad.v025Active)
    o.put("smartV025Neutral", ad.v025Neutral)
    o.put("smartV025GuardianVeto", ad.v025GuardianVeto)
    o.put("smartV025GuardianFlags", ad.v025GuardianFlags)
    o.put("smartV025GuardianReason", ad.v025GuardianReason)
    o.put("smartV025GuardianChecks", ad.v025GuardianChecks)
    o.put("smartV025TruePeakDb", ad.v025TruePeakDb.toDouble())
    o.put("smartV025FocusElement", ad.v025FocusElement)
    o.put("smartV025FocusLevel", ad.v025FocusLevel)
    o.put("smartV025FocusConfidence", ad.v025FocusConfidence.toDouble())
    o.put("smartV025FocusReason", ad.v025FocusReason)
    o.put("smartV025BassReason", ad.v025BassReason)
    o.put("smartV025BassHeavy", ad.v025BassHeavy)
    o.put("smartV025WidthRequested", ad.v025WidthRequested.toDouble())
    o.put("smartV025DepthRequested", ad.v025DepthRequested.toDouble())
    o.put("smartV025FocusRequested", ad.v025FocusRequested.toDouble())
    o.put("smartV025SphericalRequested", ad.v025SphericalRequested.toDouble())
    o.put("smartV025ReverbRequested", ad.v025ReverbRequested.toDouble())
    o.put("smartV025BassRequestedDb", ad.v025BassRequestedDb.toDouble())
    o.put("smartV025ProtectVoice", ad.v025ProtectVoice)
    o.put("smartV025AppliedWidth", ad.v025AppliedWidth.toDouble())
    o.put("smartV025AppliedDepth", ad.v025AppliedDepth.toDouble())
    o.put("smartV025AppliedFocus", ad.v025AppliedFocus.toDouble())
    o.put("smartV025AppliedSpherical", ad.v025AppliedSpherical.toDouble())
    o.put("smartV025AppliedReverb", ad.v025AppliedReverb.toDouble())
    o.put("smartV025AppliedBassDb", ad.v025AppliedBassDb.toDouble())
    o.put("smartV025OutPeak", ad.v025OutPeak.toDouble())
    o.put("smartV025InPeak", ad.v025InPeak.toDouble())
    o.put("smartV025SidePct", ad.v025SidePct.toDouble())
    o.put("smartV025Correlation", ad.v025Correlation.toDouble())
    o.put("smartV025BalanceDb", ad.v025BalanceDb.toDouble())
    o.put("smartV025DriftDb", ad.v025DriftDb.toDouble())
    o.put("smartV025RmsDeltaDb", ad.v025RmsDeltaDb.toDouble())
    o.put("smartV025BassDeltaDb", ad.v025BassDeltaDb.toDouble())
    o.put("smartV025RestDeltaDb", ad.v025RestDeltaDb.toDouble())
    o.put("smartV025Blocks", ad.v025Blocks)
    o.put("smartV025NeutralBlocks", ad.v025NeutralBlocks)
    o.put("smartV025TrimmedBlocks", ad.v025TrimmedBlocks)
    o.put("smartV025GuardianReductions", ad.v025GuardianReductions)
    o.put("smartV025PeakTrim", ad.v025PeakTrim.toDouble())
    o.put("smartV025RmsGain", ad.v025RmsGain.toDouble())
    // v0.27: unified spatial engine (requested -> accepted -> applied, neutralisation, reason).
    o.put("smartV027Engine", ad.v027Engine)
    o.put("smartV027Status", ad.v027Status)
    o.put("smartV027OrbitRaw", ad.v027OrbitRaw.toDouble())
    o.put("smartV027WideRaw", ad.v027WideRaw.toDouble())
    o.put("smartV027OrbitRequested", ad.v027OrbitRequested.toDouble())
    o.put("smartV027WideRequested", ad.v027WideRequested.toDouble())
    o.put("smartV027OrbitApplied", ad.v027OrbitApplied.toDouble())
    o.put("smartV027WideApplied", ad.v027WideApplied.toDouble())
    o.put("smartV027AzimuthHighRequested", ad.v027AzimuthHighRequested.toDouble())
    o.put("smartV027AzimuthHighApplied", ad.v027AzimuthHighApplied.toDouble())
    o.put("smartV027ElevationRequested", ad.v027ElevationRequested.toDouble())
    o.put("smartV027ElevationApplied", ad.v027ElevationApplied.toDouble())
    o.put("smartV027AirRequested", ad.v027AirRequested.toDouble())
    o.put("smartV027AirApplied", ad.v027AirApplied.toDouble())
    o.put("smartV027ReflectionsRequested", ad.v027ReflectionsRequested.toDouble())
    o.put("smartV027ReflectionsApplied", ad.v027ReflectionsApplied.toDouble())
    o.put("smartV027DryGainApplied", ad.v027DryGainApplied.toDouble())
    o.put("smartV027BassTrimApplied", ad.v027BassTrimApplied.toDouble())
    o.put("smartV027ItdUs", ad.v027ItdUs.toDouble())
    o.put("smartV027ItdHighUs", ad.v027ItdHighUs.toDouble())
    o.put("smartV027BodyDeltaDb", ad.v027BodyDeltaDb.toDouble())
    o.put("smartV027TrimFactor", ad.v027TrimFactor.toDouble())
    o.put("smartV027CeilingLimited", ad.v027CeilingLimited)
    // v0.21: musical intelligence, artistic scenes, rest and spherical propagation.
    o.put("smartAtmoCharacter", ad.character)
    o.put("smartAtmoCharacterConfidence", ad.characterConfidence.toDouble())
    o.put("smartAtmoCharacterReason", ad.characterReason)
    o.put("smartAtmoScene", ad.scene)
    o.put("smartAtmoSceneRemainingSec", ad.sceneRemainingSec)
    o.put("smartAtmoRest", ad.rest)
    o.put("smartAtmoRestRemainingSec", ad.restRemainingSec)
    o.put("smartAtmoSphereSelected", ad.sphereSelected)
    o.put("smartAtmoSphereRendered", ad.sphereRendered)
    o.put("smartAtmoSpheresPlayed", ad.spheresPlayed)
    o.put("smartAtmoSpheresCompleted", ad.spheresCompleted)
    val sd = state.smartDecision
    o.put("smartSection", sd?.section?.label ?: "")
    o.put("smartSectionConfidence", (sd?.sectionConfidence ?: 0f).toDouble())
    o.put("smartDominant", sd?.dominantElement?.label ?: "")
    o.put("smartIntervene", sd?.intervene ?: true)
    o.put("smartEnergyTrendDb", (sd?.energyTrendDb ?: 0f).toDouble())
    o.put("smartTension", (sd?.tension ?: 0f).toDouble())
    o.put("smartNovelty", (sd?.novelty ?: 0f).toDouble())
    o.put("smartTransitionMs", sd?.transitionMs ?: 1000)
    o.put("smartVoiceAnchor", sd?.voiceAnchor ?: false)
    // v0.9 artistic director: probabilistic atmosphere, intervention state, AI availability (honest: none).
    val art = sd?.artistic
    o.put("smartAtmosphere", art?.atmosphere?.label ?: "")
    o.put("smartAtmosphereConfidence", (art?.confidence ?: 0f).toDouble())
    o.put("smartUncertainty", (art?.uncertainty ?: 0f).toDouble())
    o.put("smartArtisticActive", art?.active ?: false)
    o.put("smartArtisticHeld", art?.held ?: false)
    o.put("smartArtisticLayers", art?.layers?.joinToString(" + ") { it.type.label } ?: "")
    o.put("smartArtisticReason", art?.reason ?: "")
    o.put("smartAiAvailable", art?.aiAvailable ?: false)
    o.put("smartEstimator", art?.estimator ?: "")
    // v0.8 preset management: full summary of every profile for the comparison view.
    val psArr = JSONArray()
    for (p in profiles) {
        val j = JSONObject()
        j.put("id", p.id)
        j.put("name", p.name)
        j.put("builtIn", p.builtIn)
        j.put("description", p.description)
        j.put("modeId", p.modeId.name)
        j.put("modeName", com.sonicsphere.core.modes.Modes.spec(p.modeId).name)
        j.put("layersCount", p.layers.size)
        j.put("layersSummary", p.layers.joinToString(", ") { it.type.label })
        j.put("masterIntensity", p.masterIntensity.toDouble())
        j.put("hasMix", p.mix != null)
        j.put("hasSmart", p.smart != null)
        j.put("favorite", p.favorite)
        psArr.put(j)
    }
    o.put("profilesSummary", psArr)
    o.put("masterIntensity", state.masterIntensity.toDouble())
    o.put("automation", state.automation)
    o.put("overlayEnabled", state.overlayEnabled)
    o.put("overlayStarting", state.overlayStarting)
    o.put("overlayPermitted", state.overlayPermitted)
    // v0.5 local music player (real state only; position rounded to 0.5 s so unchanged pushes stay small)
    o.put("musicAvailable", state.musicAvailable)
    o.put("musicActive", state.musicActive)
    o.put("musicPlaying", state.musicPlaying)
    o.put("musicBuffering", state.musicBuffering)
    o.put("musicTitle", state.musicTitle)
    o.put("musicArtist", state.musicArtist)
    o.put("musicAlbum", state.musicAlbum)
    o.put("musicPositionMs", (state.musicPositionMs / 500L) * 500L)
    o.put("musicDurationMs", state.musicDurationMs)
    o.put("musicIndex", state.musicIndex)
    o.put("musicQueueSize", state.musicQueueSize)
    o.put("musicRepeat", state.musicRepeat)
    o.put("musicShuffle", state.musicShuffle)
    o.put("musicError", state.musicError)
    o.put("musicImporting", state.musicImporting)
    o.put("musicImportMessage", state.musicImportMessage)
    o.put("musicFormat", state.musicFormat)
    o.put("abLoudnessMatch", state.abLoudnessMatch)
    // v0.7.2 independent software volume + loudness normalisation (real engine telemetry).
    o.put("volumePercent", state.volumePercent)
    o.put("volumeMuted", state.volumeMuted)
    o.put("volumeGainDb", state.volumeGainDb.toDouble())
    o.put("volumeClipping", state.volumeClipping)
    o.put("normMode", state.normMode)
    o.put("normEnabled", state.normEnabled)
    o.put("normTargetLufs", state.normTargetLufs.toDouble())
    o.put("normIntensity", state.normIntensity.toDouble())
    o.put("normTransitionMs", state.normTransitionMs)
    o.put("normPeakProtection", state.normPeakProtection)
    o.put("normGainDb", state.normGainDb.toDouble())
    o.put("normMeasuredLufs", if (state.normMeasuredLufs.isFinite()) state.normMeasuredLufs.toDouble() else JSONObject.NULL)
    o.put("normMeasuredPeakDb", state.normMeasuredPeakDb.toDouble())
    o.put("normSource", state.normSource)
    o.put("limiterGrDb", state.limiterGrDb.toDouble())
    o.put("bypassThroughLimiter", state.bypassThroughLimiter)
    o.put("libraryCount", state.libraryCount)
    o.put("libraryRevision", state.libraryRevision)
    return o.toString()
}

/** JavaScript interface exposed to the local assets as window.SonicBridge. */
class PlasmaBridge(
    private val hub: EngineHub,
    private val onNav: (String) -> Unit,
    private val onReady: () -> Unit,
    private val onTools: () -> Unit,
    private val onMusic: () -> Unit = {},
    private val onBack: () -> Unit = {},
) {
    @JavascriptInterface
    fun ready(page: String) = onReady()

    /** Returns to the previous screen in the real navigation history. */
    @JavascriptInterface
    fun back() = onBack()

    @JavascriptInterface
    fun tools() = onTools()

    /** Opens the native "Musique locale" sheet (mini-player library button / title tap). */
    @JavascriptInterface
    fun music() = onMusic()

    @JavascriptInterface
    fun nav(url: String) = onNav(url)

    @JavascriptInterface
    fun post(kind: String, arg: String) = PlasmaControl.handle(hub, kind, arg ?: "")
}

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Single-window host of the 7 supplied Plasma HTML pages.
 *
 * One Activity, one window, one WebView. Every page is loaded from
 * file:///android_asset/plasma/ (offline: vendored Tailwind + fonts, no INTERNET permission).
 * The legacy Compose tools stay reachable in the same window through a long press on the logo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun SonicAppRoot() {
    val hub = remember { EngineHub.get() }
    val state by hub.state.collectAsStateWithLifecycle()
    val profiles by hub.profiles.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember { context.findActivity() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val toast: (String) -> Unit = { msg ->
        mainHandler.post { Toast.makeText(context.applicationContext, msg, Toast.LENGTH_SHORT).show() }
    }
    var history by rememberSaveable(stateSaver = NavigationHistorySaver) { mutableStateOf(NavigationHistory.of("home")) }
    val currentPage = history.current
    var webRef by remember { mutableStateOf<WebView?>(null) }
    var legacyScreen by rememberSaveable { mutableStateOf<String?>(null) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var musicSheetOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val legacyOpen by rememberUpdatedState(legacyScreen != null)
    val historyNow by rememberUpdatedState(history)
    val lastPushed = remember { mutableStateOf("") }

    // Local music import (Storage Access Framework, multiple documents) and notification permission (API 33+).
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) hub.musicImport(uris)
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var notifAsked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.musicPlaying) {
        if (state.musicPlaying && !notifAsked && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifAsked = true
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Foreground tracking: the WebView animation loop and audio frames stop when the app is hidden.
    val lifecycleOwner = LocalLifecycleOwner.current
    var appForeground by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> appForeground = true
                Lifecycle.Event.ON_STOP -> appForeground = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val evalJs: (String) -> Unit = { js ->
        val run = {
            val w = webRef
            if (w != null) {
                try { w.evaluateJavascript(js, null) } catch (_: Throwable) { }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
    }
    // Computes the state JSON once per change; identical pushes are skipped (bridge.js also de-duplicates).
    val pushState: () -> Unit = {
        val json = buildPlasmaStateJson(hub.state.value, hub.profiles.value)
        if (json != lastPushed.value) {
            lastPushed.value = json
            evalJs("window.Sonic&&window.Sonic.applyState($json)")
        }
    }
    val forcePushState: () -> Unit = {
        val json = buildPlasmaStateJson(hub.state.value, hub.profiles.value)
        lastPushed.value = json
        evalJs("window.Sonic&&window.Sonic.applyState($json)")
    }
    val goPage: (String) -> Unit = { target ->
        val run: () -> Unit = {
            val next = NavigationHistory.restore(historyNow.snapshot())
            if (next.push(target)) {
                history = next
                lastPushed.value = ""
                webRef?.loadUrl("file:///android_asset/plasma/${next.current}.html")
            }
            Unit
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
        Unit
    }
    // Real back navigation: restore the previous screen and its in-memory state (same WebView/activity).
    val goBack: () -> Unit = {
        val run: () -> Unit = {
            val next = NavigationHistory.restore(historyNow.snapshot())
            val previous = next.back()
            if (previous != null) {
                history = next
                lastPushed.value = ""
                webRef?.loadUrl("file:///android_asset/plasma/$previous.html")
            }
            Unit
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
        Unit
    }
    val handleNav: (String) -> Unit = { raw ->
        val target = PlasmaControl.pageForUrl(raw)
        if (target != null) {
            goPage(target)
        } else {
            val base = raw.substringBefore('?').substringBefore('#').substringAfterLast('/')
            val scheme = raw.substringBefore(':', "").lowercase()
            if (scheme == "http" || scheme == "https") {
                toast("Lien externe bloqué : Sonic Sphere fonctionne hors-ligne")
            } else {
                toast("Page HTML non fournie : ${base.ifBlank { raw }}")
            }
        }
    }

    // The WebView draws and receives audio frames only when visible and not covered by a native sheet.
    val renderActive = appForeground && !sheetOpen && !musicSheetOpen && !legacyOpen
    val renderActiveNow by rememberUpdatedState(renderActive)
    LaunchedEffect(renderActive) {
        evalJs("window.Sonic&&window.Sonic.setForeground(${if (renderActive) "true" else "false"})")
    }
    // The audio thread only runs FFT/waveform when a page that draws them is actually visible.
    val visualsNeedAudio = renderActive && currentPage in setOf("home", "modes", "visualizer", "widget")
    LaunchedEffect(visualsNeedAudio) { hub.setVisualizerActive(visualsNeedAudio) }
    DisposableEffect(Unit) { onDispose { hub.setVisualizerActive(false) } }

    // Push the engine state to the page whenever it changes (or when a page signals it is ready).
    LaunchedEffect(state, profiles) { pushState() }

    // Real audio measurements: ~30 Hz while audio plays (aligned with the 30 FPS canvas cap and the
    // ~43 ms analyzer hop), 2 Hz when paused, 0 when hidden or covered. V0.7.3 sent frames at 15 Hz
    // (66 ms), which added up to ~66 ms of avoidable latency before the canvas even saw the data.
    LaunchedEffect(Unit) {
        val spectrum = FloatArray(EngineCore.SPECTRUM_BANDS)
        val waveform = FloatArray(EngineCore.WAVE_POINTS)
        while (isActive) {
            if (!renderActiveNow) {
                delay(200)
                continue
            }
            val playing = hub.state.value.playing
            delay(if (playing) 33 else 500)
            if (!renderActiveNow) continue
            val w = webRef ?: continue
            val s = hub.state.value
            hub.copySpectrum(spectrum)
            val frame = JSONObject()
            frame.put("rms", s.levels.rms.toDouble())
            frame.put("peak", s.levels.peak.toDouble())
            frame.put("beat", s.beat.toDouble())
            val arr = JSONArray()
            for (v in spectrum) arr.put(v.toDouble())
            frame.put("spectrum", arr)
            hub.copyWaveform(waveform)
            val waveArr = JSONArray()
            for (v in waveform) waveArr.put(v.toDouble())
            frame.put("waveform", waveArr)
            frame.put("sentAtMs", android.os.SystemClock.elapsedRealtime().toDouble())
            val js = "window.Sonic&&window.Sonic.applyAudio($frame)"
            withContext(Dispatchers.Main) {
                try { w.evaluateJavascript(js, null) } catch (_: Throwable) { }
            }
        }
    }

    BackHandler {
        when {
            legacyScreen != null -> legacyScreen = null
            musicSheetOpen -> musicSheetOpen = false
            sheetOpen -> sheetOpen = false
            history.canGoBack -> goBack()
            else -> activity?.finish()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF09080E)).systemBarsPadding()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                    setBackgroundColor(android.graphics.Color.parseColor("#09080E"))
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.allowContentAccess = false
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val url = request?.url?.toString() ?: return true
                            handleNav(url)
                            return true
                        }

                        @Deprecated("Deprecated in Java")
                        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                            handleNav(url ?: "")
                            return true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            val json = buildPlasmaStateJson(hub.state.value, hub.profiles.value)
                            lastPushed.value = json
                            evaluateJavascript("window.Sonic&&window.Sonic.applyState($json)", null)
                            evaluateJavascript("window.Sonic&&window.Sonic.setForeground(${if (renderActiveNow) "true" else "false"})", null)
                        }
                    }
                    addJavascriptInterface(
                        PlasmaBridge(
                            hub = hub,
                            onNav = { url -> mainHandler.post { handleNav(url) }; Unit },
                            onReady = { mainHandler.post { forcePushState() }; Unit },
                            onTools = { mainHandler.post { sheetOpen = true }; Unit },
                            onMusic = { mainHandler.post { sheetOpen = false; musicSheetOpen = true }; Unit },
                            onBack = { mainHandler.post { goBack() }; Unit },
                        ),
                        "SonicBridge",
                    )
                    webRef = this
                    loadUrl("file:///android_asset/plasma/$currentPage.html")
                }
            },
            update = { webRef = it },
        )

        // (The long press on the logo is detected inside the WebView: bridge.js calls SonicBridge.tools().)

        if (currentPage == "widget") {
            TextButton(
                onClick = { goPage("home") },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            ) {
                Text("← Accueil Plasma", color = SonicColors.Blue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (legacyScreen != null) {
            Surface(modifier = Modifier.fillMaxSize(), color = SonicColors.Graphite900) {
                LegacyAppRoot(
                    initialScreen = AppScreen.entries.firstOrNull { it.name == legacyScreen } ?: AppScreen.HOME,
                    onClose = { legacyScreen = null },
                )
            }
        }

        if (sheetOpen) {
            ModalBottomSheet(
                onDismissRequest = { sheetOpen = false },
                containerColor = SonicColors.Graphite800,
                contentColor = SonicColors.TextPrimary,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                ) {
                    Text("Outils Sonic Sphere", color = SonicColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        "Interface Plasma (7 pages HTML) · moteur DSP natif",
                        color = SonicColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                    )
                    ToolRow(
                        title = "Musique locale (lecteur)",
                        subtitle = when {
                            state.musicActive && state.musicPlaying -> "En cours : ${state.musicTitle}${if (state.musicArtist.isNotBlank()) " — ${state.musicArtist}" else ""}"
                            state.musicActive -> "En pause : ${state.musicTitle} · ${state.musicPositionMs / 1000}s / ${state.musicDurationMs / 1000}s"
                            state.libraryCount > 0 -> "${state.libraryCount} morceau${if (state.libraryCount > 1) "x" else ""} · bibliothèque, file d'attente, A/B"
                            else -> "Importer des fichiers audio (SAF), lire, file d'attente, A/B"
                        },
                    ) { sheetOpen = false; musicSheetOpen = true }
                    ToolRow(
                        title = "Générateur interne (démo)",
                        subtitle = "Ancienne source de démonstration 48 kHz (sans fichier importé)",
                    ) { sheetOpen = false; hub.playLegacyDemo() }
                    if (state.playing || state.musicPlaying) {
                        ToolRow(
                            title = "Pause lecture",
                            subtitle = "Met en pause la musique ou le générateur interne",
                        ) { sheetOpen = false; hub.pausePlayback() }
                    }
                    ToolRow(
                        title = "Widget 4×2 (HTML)",
                        subtitle = "Ouvre la page widget dans la même fenêtre",
                    ) { sheetOpen = false; goPage("widget") }
                    Spacer(Modifier.height(6.dp))
                    val tools = listOf(
                        AppScreen.HOME to "Accueil (ancienne interface Compose)",
                        AppScreen.MODES to "Modes — catalogue complet 32 modes + 2 modes Intelligence",
                        AppScreen.STUDIO to "Studio — EQ 10 bandes, basses, clarté",
                        AppScreen.PROFILES to "Profils — import / export / favoris",
                        AppScreen.DEVICES to "Appareils — source, sortie, head tracking, overlay",
                        AppScreen.MIX to "MIX — automatisation par règles",
                        AppScreen.SMART to "SMART — analyse locale du signal",
                        AppScreen.DIAGNOSTICS to "Diagnostic — capacités et mesures",
                        AppScreen.DISCOVER to "Découvrir — tutoriel",
                        AppScreen.GUIDE to "Guide des fonctionnalités",
                        AppScreen.EXTERNAL_AUDIO to "Compatibilité audio externe — état réel, diagnostic",
                        AppScreen.ANALYZER to "Analyseur musical — BPM, spectre, limiteur, SMART",
                    )
                    for ((screen, subtitle) in tools) {
                        ToolRow(title = screen.title, subtitle = subtitle) {
                            sheetOpen = false
                            legacyScreen = screen.name
                        }
                    }
                }
            }
        }

        if (musicSheetOpen) {
            ModalBottomSheet(
                onDismissRequest = { musicSheetOpen = false },
                containerColor = SonicColors.Graphite800,
                contentColor = SonicColors.TextPrimary,
            ) {
                MusicSheetContent(
                    hub = hub,
                    state = state,
                    onImport = {
                        try {
                            importLauncher.launch(arrayOf("audio/*", "application/ogg", "application/octet-stream", "application/x-flac"))
                        } catch (_: Throwable) {
                            toast("Sélecteur de fichiers indisponible sur cet appareil")
                        }
                    },
                    onClose = { musicSheetOpen = false },
                    onOpenSound = {
                        musicSheetOpen = false
                        sheetOpen = false
                        legacyScreen = AppScreen.MODES.name
                    },
                )
            }
        }
    }
}

@Composable
private fun ToolRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(SonicColors.Graphite700.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(title, color = SonicColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = SonicColors.TextSecondary, fontSize = 11.sp)
        }
    }
}
