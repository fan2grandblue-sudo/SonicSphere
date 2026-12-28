package com.sonicsphere.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicsphere.core.navigation.NavigationHistory
import com.sonicsphere.service.EngineHub
import kotlinx.coroutines.launch

/* All destinations: 7 main tabs + 5 secondary screens. */
enum class AppScreen(val title: String, val subtitle: String, val icon: ImageVector, val isMainTab: Boolean) {
    HOME("Accueil", "Sonic Core & lecture", Icons.Default.Home, true),
    MODES("Modes", "Catalogue & CUSTOM", Icons.AutoMirrored.Filled.List, true),
    STUDIO("Studio", "EQ, basses & clarté", Icons.Default.Build, true),
    PROFILES("Préréglages", "Profils, favoris, import", Icons.Default.Favorite, true),
    DEVICES("Appareils", "Head Tracking, source, sortie, overlay", Icons.Default.Place, true),
    // v0.21: the Visualizer leaves the main navigation; the SMART tab takes its place.
    SMART("SMART", "Direction musicale & immersive", Icons.Default.Star, true),
    SETTINGS("Paramètres", "Apparence, aide, système", Icons.Default.Settings, true),

    VISUALIZER("Visualiseur", "Six rendus temps réel", Icons.Default.Star, false),
    MIX("MIX", "Automatisation par règles", Icons.Default.Build, false),
    DIAGNOSTICS("Diagnostic", "Capacités & mesures", Icons.Default.Info, false),
    DISCOVER("Découvrir", "Sonic Sphere en 5 étapes", Icons.Default.Info, false),
    GUIDE("Guide des fonctionnalités", "Documentation intégrée", Icons.Default.Info, false),
    EXTERNAL_AUDIO("Audio externe", "Compatibilité et diagnostic de capture", Icons.Default.Place, false),
    ANALYZER("Analyseur", "Mesures musicales en temps réel", Icons.Default.Star, false),
}

private val mainTabs = AppScreen.entries.filter { it.isMainTab }

/**
 * Legacy Compose tools (v0.3 screens). Kept intact and opened in the same window from the
 * "Outils" sheet of the Plasma HTML interface (long press on the logo).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegacyAppRoot(initialScreen: AppScreen = AppScreen.HOME, onClose: (() -> Unit)? = null) {
    val hub = remember { EngineHub.get() }
    val state by hub.state.collectAsStateWithLifecycle()
    val profiles by hub.profiles.collectAsStateWithLifecycle()
    // v0.7.2: real back stack for the legacy tools too (no duplicate screens, state preserved).
    var navStack by rememberSaveable { mutableStateOf(listOf(initialScreen.name)) }
    val current = AppScreen.entries.firstOrNull { it.name == navStack.lastOrNull() } ?: AppScreen.HOME
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg ->
        if (msg.isNotBlank()) {
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }
    }
    val navigate: (AppScreen) -> Unit = { dest ->
        val h = NavigationHistory.restore(navStack, initialScreen.name)
        if (h.push(dest.name)) navStack = h.snapshot()
    }
    val goBack: () -> Unit = {
        val h = NavigationHistory.restore(navStack, initialScreen.name)
        if (h.back() != null) navStack = h.snapshot()
    }

    // Android Back: return to the previous screen (real stack), then to the root.
    BackHandler(enabled = navStack.size > 1) { goBack() }

    // FFT/waveform are computed only while a screen that draws them is actually visible
    // (the Visualizer screen and the legacy Home screen, which renders SonicCoreView).
    LaunchedEffect(current) { hub.setVisualizerActive(current == AppScreen.VISUALIZER || current == AppScreen.HOME) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { hub.setVisualizerActive(false) } }

    // Apply the stored accent as soon as the hub state is available.
    LaunchedEffect(state.accentKey) {
        SonicColors.setAccent(AccentTheme.fromKey(state.accentKey))
    }

    LaunchedEffect(state.message) {
        val msg = state.message
        if (msg.isNotBlank()) {
            snackbarHostState.showSnackbar(msg)
            hub.clearTransientMessage()
        }
    }

    Scaffold(
        containerColor = SonicColors.Graphite900,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (navStack.size > 1) {
                        IconButton(onClick = goBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = SonicColors.TextPrimary)
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            current.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = SonicColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            current.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = SonicColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                },
                actions = {
                    if (onClose != null) {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Default.Close, contentDescription = "Retour à l'interface Plasma", tint = SonicColors.TextSecondary)
                        }
                    }
                    IconButton(onClick = { navigate(AppScreen.SETTINGS) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Paramètres", tint = if (current == AppScreen.SETTINGS) SonicColors.Blue else SonicColors.TextSecondary)
                    }
                    IconButton(onClick = { navigate(AppScreen.DISCOVER) }) {
                        Icon(Icons.Default.Info, contentDescription = "Découvrir Sonic Sphere", tint = if (current == AppScreen.DISCOVER) SonicColors.Blue else SonicColors.TextSecondary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF070A12),
                    titleContentColor = SonicColors.TextPrimary,
                    actionIconContentColor = SonicColors.TextSecondary,
                ),
            )
        },
        bottomBar = {
            Surface(color = Color(0xFF0A0F1B), tonalElevation = 0.dp) {
                Column {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(Color(0x14FFFFFF)).size(width = 1.dp, height = 1.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (tab in mainTabs) {
                            val selected = current == tab
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { navigate(tab) }
                                    .padding(vertical = 6.dp, horizontal = 1.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) SonicColors.Blue.copy(alpha = 0.16f) else Color.Transparent)
                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                ) {
                                    Icon(tab.icon, contentDescription = tab.title, tint = if (selected) SonicColors.Blue else SonicColors.TextSecondary, modifier = Modifier.size(20.dp))
                                }
                                Text(
                                    tab.title,
                                    fontSize = 8.5.sp,
                                    maxLines = 1,
                                    color = if (selected) SonicColors.Blue else SonicColors.TextSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (current) {
                AppScreen.HOME -> HomeScreen(hub, state, onNavigate = navigate, notify = notify)
                AppScreen.MODES -> ModesScreen(hub, state, notify = notify)
                AppScreen.STUDIO -> StudioScreen(hub, state, notify = notify)
                AppScreen.PROFILES -> ProfilesScreen(hub, state, profiles, notify = notify, onNavigate = navigate)
                AppScreen.DEVICES -> DevicesScreen(hub, state, notify = notify)
                AppScreen.VISUALIZER -> VisualizerScreen(hub, state)
                AppScreen.SETTINGS -> SettingsScreen(hub, state, notify = notify, onNavigate = navigate)
                AppScreen.MIX -> MixScreen(hub, state, notify = notify)
                AppScreen.SMART -> SmartScreen(hub, state, notify = notify)
                AppScreen.DIAGNOSTICS -> DiagnosticsScreen(hub, state)
                AppScreen.DISCOVER -> DiscoverScreen(state, onNavigate = navigate, onReplayTutorial = { hub.replayTutorial() })
                AppScreen.GUIDE -> GuideScreen()
                AppScreen.EXTERNAL_AUDIO -> ExternalAudioScreen(hub, state, notify = notify)
                AppScreen.ANALYZER -> AnalyzerScreen(hub, state, notify = notify)
            }
        }
    }

    // First-launch tutorial (replayable from Settings / Discover).
    if (!state.tutorialSeen) {
        TutorialDialog(onDone = { hub.markTutorialSeen() })
    }
}
