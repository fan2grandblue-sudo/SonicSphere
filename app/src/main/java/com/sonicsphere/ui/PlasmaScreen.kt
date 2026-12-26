package com.sonicsphere.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.modes.ModeId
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

    /** Maps a visualizer style button (plasma / particles / bars / rings) to a real visualizer key. */
    fun visualKey(style: String): String? = when (style.trim().lowercase()) {
        "plasma" -> "sonic_core"
        "particles" -> "particles"
        "bars" -> "spectrum"
        "rings" -> "orbital"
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
            "visualizer.html", "plasmavisualizer.html" -> "visualizer"
            "settings.html", "plasmasettings.html" -> "settings"
            "widget.html", "sonic_sphere_widget_android_4x2.html" -> "widget"
            else -> null
        }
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
            "bass" -> hub.setQuickTone((arg.toFloatOrNull() ?: 0f).coerceIn(0f, 12f), s.quickClarity, s.quickSpace)
            "clarity" -> hub.setQuickTone(s.quickBassDb, (arg.toFloatOrNull() ?: 0f).coerceIn(0f, 1f), s.quickSpace)
            "space" -> hub.setQuickTone(s.quickBassDb, s.quickClarity, (arg.toFloatOrNull() ?: 0f).coerceIn(0f, 1f))
            "preset" -> presetIdFor(arg)?.let { hub.applyPresetById(it) }
            "presetById" -> if (arg.isNotBlank()) hub.applyPresetById(arg)
            "presetCycle" -> hub.cycleHomePreset()
            "smart" -> if (arg == "on") hub.startSmart() else hub.stopSmart()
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
        }
    }
}

/** Builds the JSON pushed to window.Sonic.applyState (real engine state, no invented values). */
fun buildPlasmaStateJson(state: HubState, profiles: List<Profile>): String {
    val o = JSONObject()
    o.put("playing", state.playing)
    o.put("bypass", state.bypass)
    o.put("accent", state.accentKey)
    o.put("mode", state.activeMode.name)
    o.put("modeName", state.activeModeName)
    o.put("profileId", state.activeProfileId ?: JSONObject.NULL)
    o.put("profileName", state.activeProfileName ?: JSONObject.NULL)
    val homeNames = mapOf("ap_music" to "Music", "ap_cinema" to "Cinema", "ap_gaming" to "Gaming", "ap_night" to "Night")
    val id = state.activeProfileId
    val label = when {
        id != null && homeNames.containsKey(id) -> homeNames[id]
        id != null -> profiles.firstOrNull { it.id == id }?.name ?: "Custom"
        state.automation == "SMART" -> "SMART"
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
        val detail = buildString {
            append(p.modeId.name.lowercase().replace('_', ' '))
            if (p.layers.isNotEmpty()) append(" · ").append(p.layers.size).append(if (p.layers.size > 1) " couches" else " couche")
        }
        c.put("detail", detail)
        custom.put(c)
    }
    o.put("customPresets", custom)
    return o.toString()
}

/** JavaScript interface exposed to the local assets as window.SonicBridge. */
class PlasmaBridge(
    private val hub: EngineHub,
    private val onNav: (String) -> Unit,
    private val onReady: () -> Unit,
    private val onTools: () -> Unit,
) {
    @JavascriptInterface
    fun ready(page: String) = onReady()

    @JavascriptInterface
    fun tools() = onTools()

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
    var currentPage by rememberSaveable { mutableStateOf("home") }
    var webRef by remember { mutableStateOf<WebView?>(null) }
    var legacyScreen by rememberSaveable { mutableStateOf<String?>(null) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val legacyOpen by rememberUpdatedState(legacyScreen != null)
    val pageNow by rememberUpdatedState(currentPage)

    val evalJs: (String) -> Unit = { js ->
        val run = {
            val w = webRef
            if (w != null) {
                try { w.evaluateJavascript(js, null) } catch (_: Throwable) { }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
    }
    val pushState: () -> Unit = {
        val json = buildPlasmaStateJson(hub.state.value, hub.profiles.value)
        evalJs("window.Sonic&&window.Sonic.applyState($json)")
    }
    val goPage: (String) -> Unit = { target ->
        val run: () -> Unit = {
            currentPage = target
            webRef?.loadUrl("file:///android_asset/plasma/$target.html")
            Unit
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
        Unit
    }
    val handleNav: (String) -> Unit = { raw ->
        val target = PlasmaControl.pageForUrl(raw)
        if (target != null) {
            if (target != pageNow) {
                currentPage = target
                webRef?.loadUrl("file:///android_asset/plasma/$target.html")
            }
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

    // Push the engine state to the page whenever it changes (or when a page signals it is ready).
    LaunchedEffect(state, profiles) { pushState() }

    // Push real audio measurements at ~15 Hz for the canvas animations.
    LaunchedEffect(Unit) {
        val spectrum = FloatArray(EngineCore.SPECTRUM_BANDS)
        while (isActive) {
            delay(66)
            if (legacyOpen) continue
            val w = webRef ?: continue
            if (sheetOpen) continue
            val s = hub.state.value
            hub.copySpectrum(spectrum)
            val frame = JSONObject()
            frame.put("rms", s.levels.rms.toDouble())
            frame.put("peak", s.levels.peak.toDouble())
            frame.put("beat", s.beat.toDouble())
            val arr = JSONArray()
            for (v in spectrum) arr.put(v.toDouble())
            frame.put("spectrum", arr)
            val js = "window.Sonic&&window.Sonic.applyAudio($frame)"
            withContext(Dispatchers.Main) {
                try { w.evaluateJavascript(js, null) } catch (_: Throwable) { }
            }
        }
    }

    BackHandler {
        when {
            legacyScreen != null -> legacyScreen = null
            sheetOpen -> sheetOpen = false
            currentPage != "home" -> goPage("home")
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
                            evaluateJavascript("window.Sonic&&window.Sonic.applyState($json)", null)
                        }
                    }
                    addJavascriptInterface(
                        PlasmaBridge(
                            hub = hub,
                            onNav = { url -> mainHandler.post { handleNav(url) }; Unit },
                            onReady = { mainHandler.post { pushState() }; Unit },
                            onTools = { mainHandler.post { sheetOpen = true }; Unit },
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
                        title = if (state.playing) "Arrêter la lecture" else "Lire (générateur interne)",
                        subtitle = if (state.playing) "Lecture en cours — ${state.activeModeName}" else "Démarre la source de démonstration 48 kHz",
                    ) { sheetOpen = false; hub.togglePlay() }
                    ToolRow(
                        title = "Widget 4×2 (HTML)",
                        subtitle = "Ouvre la page widget dans la même fenêtre",
                    ) { sheetOpen = false; goPage("widget") }
                    Spacer(Modifier.height(6.dp))
                    val tools = listOf(
                        AppScreen.HOME to "Accueil (ancienne interface Compose)",
                        AppScreen.MODES to "Modes — catalogue complet 29 modes",
                        AppScreen.STUDIO to "Studio — EQ 10 bandes, basses, clarté",
                        AppScreen.PROFILES to "Profils — import / export / favoris",
                        AppScreen.DEVICES to "Appareils — source, sortie, head tracking, overlay",
                        AppScreen.MIX to "MIX — automatisation par règles",
                        AppScreen.SMART to "SMART — analyse locale du signal",
                        AppScreen.DIAGNOSTICS to "Diagnostic — capacités et mesures",
                        AppScreen.DISCOVER to "Découvrir — tutoriel",
                        AppScreen.GUIDE to "Guide des fonctionnalités",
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
