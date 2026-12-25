package com.sonicsphere.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonicsphere.service.EngineHub
import kotlinx.coroutines.launch

/** All destinations of the application: 5 main tabs + 3 secondary screens. */
enum class AppScreen(val title: String, val subtitle: String, val icon: ImageVector, val isMainTab: Boolean) {
    HOME("Accueil", "Moteur & lecture", Icons.Default.Home, true),
    MODES("Modes", "Catalogue & CUSTOM", Icons.AutoMirrored.Filled.List, true),
    MIX("MIX", "Automatisation par règles", Icons.Default.Build, true),
    SMART("SMART", "Analyse locale du signal", Icons.Default.Star, true),
    PROFILES("Profils", "Favoris, import, export", Icons.Default.Favorite, true),
    VISUALIZER("Visualiseur", "Sphère, spectre & couches", Icons.Default.Place, false),
    SETTINGS("Réglages", "Sortie, sources, permissions", Icons.Default.Settings, false),
    DIAGNOSTICS("Diagnostic", "Capacités & mesures", Icons.Default.Info, false),
}

private val SecondaryScreens = listOf(AppScreen.VISUALIZER, AppScreen.SETTINGS, AppScreen.DIAGNOSTICS)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SonicAppRoot() {
    val hub = remember { EngineHub.get() }
    val state by hub.state.collectAsStateWithLifecycle()
    val profiles by hub.profiles.collectAsStateWithLifecycle()
    var screenName by rememberSaveable { mutableStateOf(AppScreen.HOME.name) }
    val current = AppScreen.entries.firstOrNull { it.name == screenName } ?: AppScreen.HOME
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg ->
        if (msg.isNotBlank()) {
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }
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
                title = {
                    Column {
                        Text(
                            "Sonic Sphere",
                            style = MaterialTheme.typography.titleLarge,
                            color = SonicColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            current.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = SonicColors.TextSecondary,
                        )
                    }
                },
                actions = {
                    for (dest in SecondaryScreens) {
                        IconButton(onClick = { screenName = dest.name }) {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.title,
                                tint = if (current == dest) SonicColors.Blue else SonicColors.TextSecondary,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0D1322),
                    titleContentColor = SonicColors.TextPrimary,
                    actionIconContentColor = SonicColors.TextSecondary,
                ),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SonicColors.Graphite800, tonalElevation = 0.dp) {
                for (tab in AppScreen.entries.filter { it.isMainTab }) {
                    NavigationBarItem(
                        selected = current == tab,
                        onClick = { screenName = tab.name },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title, fontSize = 11.sp, maxLines = 1) },
                        alwaysShowLabel = true,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SonicColors.Blue,
                            selectedTextColor = SonicColors.Blue,
                            indicatorColor = SonicColors.Blue.copy(alpha = 0.16f),
                            unselectedIconColor = SonicColors.TextSecondary,
                            unselectedTextColor = SonicColors.TextSecondary,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (current) {
                AppScreen.HOME -> HomeScreen(hub, state, onNavigate = { dest -> screenName = dest.name }, notify = notify)
                AppScreen.MODES -> ModesScreen(hub, state, notify = notify)
                AppScreen.MIX -> MixScreen(hub, state, notify = notify)
                AppScreen.SMART -> SmartScreen(hub, state, notify = notify)
                AppScreen.PROFILES -> ProfilesScreen(hub, state, profiles, notify = notify, onNavigate = { dest -> screenName = dest.name })
                AppScreen.VISUALIZER -> VisualizerScreen(hub, state)
                AppScreen.SETTINGS -> SettingsScreen(hub, state, notify = notify)
                AppScreen.DIAGNOSTICS -> DiagnosticsScreen(hub, state)
            }
        }
    }
}
