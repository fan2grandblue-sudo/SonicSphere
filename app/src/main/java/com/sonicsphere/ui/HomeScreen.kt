package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonicsphere.core.engine.Conflict
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlin.math.roundToInt

/**
 * Main screen organised around the Sonic Core. The hero view is always live
 * (real engine data), with the essential controls overlaid and secondary
 * settings folded into a collapsible panel.
 */
@Composable
fun HomeScreen(
    hub: EngineHub,
    state: HubState,
    onNavigate: (AppScreen) -> Unit,
    notify: (String) -> Unit,
) {
    var quickPanel by remember { mutableStateOf(false) }
    val activeLayers = state.layers.count { it.enabled && it.mix > 0.001f }

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ------------------------------------------------------------ Hero: Sonic Core
            val heroShape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(352.dp)
                    .clip(heroShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFF0D1526), Color(0xFF05070D))))
                    .border(
                        BorderStroke(
                            1.dp,
                            Brush.linearGradient(
                                listOf(SonicColors.Blue.copy(alpha = 0.55f), Color(0x11FFFFFF), SonicColors.Violet.copy(alpha = 0.45f)),
                            ),
                        ),
                        heroShape,
                    ),
            ) {
                SonicCoreView(
                    hub = hub,
                    state = state,
                    kind = VisualizerKind.SONIC_CORE,
                    modifier = Modifier.fillMaxSize(),
                    visualMode = VisualMode.fromKey(state.visualMode),
                    treatmentKey = "${state.activeModeName}|${state.activeProfileId ?: ""}|${state.layers.size}|${state.bypass}",
                    showIdleBadge = false,
                )

                // Top-left: engine state and source.
                Row(
                    modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(color = Color(0x99070A12), shape = RoundedCornerShape(14.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusDot(if (state.playing) SonicColors.Success else SonicColors.TextSecondary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (state.playing) "Moteur actif" else "En veille",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.playing) SonicColors.Success else SonicColors.TextSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(color = Color(0x99070A12), shape = RoundedCornerShape(14.dp)) {
                        Text(
                            state.sourceKind.label,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = SonicColors.TextPrimary,
                        )
                    }
                }

                // Top-right: active mode / profile (tap → Modes).
                Column(
                    modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).clickable { onNavigate(AppScreen.MODES) },
                    horizontalAlignment = Alignment.End,
                ) {
                    Surface(color = SonicColors.Blue.copy(alpha = 0.14f), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, SonicColors.Blue.copy(alpha = 0.5f))) {
                        Text(
                            state.activeModeName,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = SonicColors.Blue,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (state.automation != "NONE") {
                        Spacer(Modifier.height(6.dp))
                        val col = if (state.automation == "MIX") SonicColors.Violet else SonicColors.Success
                        Surface(color = Color(0x99070A12), shape = RoundedCornerShape(12.dp)) {
                            Text(
                                when (state.automation) {
                                    "MIX" -> "MIX · ${state.mixScene.ifBlank { "actif" }}"
                                    else -> "SMART · ${state.smartDecision?.content?.label ?: "analyse"}"
                                },
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = col,
                            )
                        }
                    }
                    if (state.bypass) {
                        Spacer(Modifier.height(6.dp))
                        Surface(color = SonicColors.Warning.copy(alpha = 0.16f), shape = RoundedCornerShape(12.dp)) {
                            Text(
                                "Bypass — signal original",
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = SonicColors.Warning,
                            )
                        }
                    }
                }

                // Bottom overlay: essential controls only.
                Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
                    // Activity meter (real output RMS).
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                        LevelMeter(level = (state.levels.rms * 3.5f).coerceIn(0f, 1f), modifier = Modifier.weight(1f), color = if (state.bypass) SonicColors.TextSecondary else SonicColors.Blue)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "%.3f".format(state.levels.rms),
                            style = MaterialTheme.typography.labelSmall,
                            color = SonicColors.TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        HeroChip(
                            text = if (state.bypass) "Bypass actif" else "Bypass",
                            color = if (state.bypass) SonicColors.Warning else SonicColors.TextSecondary,
                            active = state.bypass,
                            onClick = { hub.toggleBypass() },
                        )
                        Button(
                            onClick = { hub.togglePlay() },
                            shape = CircleShape,
                            modifier = Modifier.size(62.dp),
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.playing) SonicColors.Blue else SonicColors.Violet,
                                contentColor = Color(0xFF04121C),
                            ),
                        ) {
                            if (state.playing) {
                                Text("❚❚", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = Color(0xFF04121C))
                            } else {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Lecture", modifier = Modifier.size(34.dp))
                            }
                        }
                        HeroChip(
                            text = "Réglages",
                            color = if (quickPanel) SonicColors.Blue else SonicColors.TextSecondary,
                            active = quickPanel,
                            onClick = { quickPanel = !quickPanel },
                            icon = Icons.Default.Settings,
                        )
                    }
                }
            }

            // ------------------------------------------------------------ Live facts
            SectionCard(accent = SonicColors.Blue) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatPill("Source", state.sourceKind.label, Modifier.weight(1f))
                    StatPill("Mode", state.activeModeName, Modifier.weight(1f), SonicColors.Blue)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatPill("Préréglage", state.activeProfileName ?: "Mode seul", Modifier.weight(1f), SonicColors.Violet)
                    StatPill("Traitement", when (state.automation) { "MIX" -> "MIX"; "SMART" -> "SMART"; else -> "$activeLayers couche${if (activeLayers > 1) "s" else ""}" }, Modifier.weight(1f), SonicColors.Success)
                }
            }

            // ------------------------------------------------------------ Quick access
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                QuickTile("Modes", Icons.AutoMirrored.Filled.List, SonicColors.Blue, Modifier.weight(1f)) { onNavigate(AppScreen.MODES) }
                QuickTile("Studio", Icons.Default.Build, SonicColors.Cyan, Modifier.weight(1f)) { onNavigate(AppScreen.STUDIO) }
                QuickTile("Préréglages", Icons.Default.Favorite, SonicColors.Violet, Modifier.weight(1f)) { onNavigate(AppScreen.PROFILES) }
                QuickTile("Appareils", Icons.Default.Settings, SonicColors.Success, Modifier.weight(1f)) { onNavigate(AppScreen.DEVICES) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val mixOn = state.automation == "MIX"
                val smartOn = state.automation == "SMART"
                QuickTile(if (mixOn) "MIX actif" else "MIX", Icons.Default.Build, if (mixOn) SonicColors.Violet else SonicColors.TextSecondary, Modifier.weight(1f)) { onNavigate(AppScreen.MIX) }
                QuickTile(if (smartOn) "SMART actif" else "SMART", Icons.Default.Star, if (smartOn) SonicColors.Success else SonicColors.TextSecondary, Modifier.weight(1f)) { onNavigate(AppScreen.SMART) }
                QuickTile("Visualiseur", Icons.Default.Star, SonicColors.Cyan, Modifier.weight(1f)) { onNavigate(AppScreen.VISUALIZER) }
                QuickTile("Guide", Icons.Default.Favorite, SonicColors.TextSecondary, Modifier.weight(1f)) { onNavigate(AppScreen.GUIDE) }
            }

            // ------------------------------------------------------------ Collapsible quick settings
            if (quickPanel) {
                SectionCard(title = "Réglages rapides", subtitle = "Volume logiciel, normalisation, intensité globale et garde-fous", accent = SonicColors.Blue) {
                    // v0.7.2 independent software volume (0..150 %, mute, smoothing 30 ms).
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Volume logiciel", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        Text(
                            if (state.volumeMuted) "MUTE" else "${state.volumePercent} % · ${formatDb(state.volumeGainDb)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.volumeMuted) SonicColors.Warning else SonicColors.Blue,
                        )
                    }
                    Slider(
                        value = state.volumePercent.toFloat().coerceIn(0f, 150f),
                        onValueChange = { hub.setVolumePercent(it.roundToInt()) },
                        valueRange = 0f..150f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { hub.stepVolume(-5) }, modifier = Modifier.weight(1f)) { Text("− 5 %") }
                        OutlinedButton(onClick = { hub.stepVolume(5) }, modifier = Modifier.weight(1f)) { Text("+ 5 %") }
                        OutlinedButton(onClick = { hub.toggleVolumeMute() }, modifier = Modifier.weight(1f)) { Text(if (state.volumeMuted) "Unmute" else "Mute") }
                    }
                    if (state.volumeClipping) {
                        Text(
                            "Volume > 100 % : limiteur actif (−%.1f dB). Baissez le volume pour éviter toute compression.".format(state.limiterGrDb),
                            style = MaterialTheme.typography.bodySmall,
                            color = SonicColors.Warning,
                        )
                    }
                    // v0.7.2 loudness normalisation (OFF / TRACK / SMART).
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Normalisation", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        Text(
                            if (state.normEnabled) "${state.normMode} · ${formatDb(state.normGainDb)}" else "OFF",
                            style = MaterialTheme.typography.labelMedium,
                            color = SonicColors.Violet,
                        )
                    }
                    val normModes = listOf("OFF", "TRACK", "SMART")
                    ChipRow(
                        options = listOf("OFF", "TRACK", "SMART"),
                        selectedIndex = normModes.indexOf(state.normMode).coerceAtLeast(0),
                        onSelect = { hub.setLoudnessMode(normModes[it]) },
                        accent = SonicColors.Violet,
                    )
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Cible de normalisation", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        Text("%.0f LUFS".format(state.normTargetLufs), style = MaterialTheme.typography.labelMedium, color = SonicColors.Violet)
                    }
                    Slider(
                        value = state.normTargetLufs.coerceIn(-24f, -12f),
                        onValueChange = { hub.setLoudnessTarget(it) },
                        valueRange = -24f..-12f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.normEnabled) {
                        Text(
                            if (state.normMeasuredLufs.isFinite()) "Mesuré : %.1f LUFS · source : %s".format(state.normMeasuredLufs, state.normSource.ifBlank { "—" }) else "Analyse en cours (2 s de flux) · source : ${state.normSource.ifBlank { "aucune métadonnée" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SonicColors.TextSecondary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Intensité globale", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        Text("${(state.masterIntensity * 100).roundToInt()} %", style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                    }
                    Slider(
                        value = state.masterIntensity.coerceIn(0f, 1.5f),
                        onValueChange = { hub.setMasterIntensity(it) },
                        valueRange = 0f..1.5f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Gain global", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        Text(formatDb(state.masterGainDb), style = MaterialTheme.typography.labelMedium, color = SonicColors.Cyan)
                    }
                    Slider(
                        value = state.masterGainDb.coerceIn(-12f, 12f),
                        onValueChange = { hub.setMasterGainDb(it) },
                        valueRange = -12f..12f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ToggleRow(
                        title = "Mode économie d'énergie",
                        subtitle = "État publié à 5 Hz, visuels allégés. Le DSP audio n'est pas dégradé.",
                        checked = state.energyMode,
                        onCheckedChange = { hub.setEnergyMode(it) },
                    )
                    MeterRow("Crête de sortie", state.levels.peak, "%.2f".format(state.levels.peak), SonicColors.Blue)
                    MeterRow("RMS de sortie", state.levels.rms * 3f, "%.3f".format(state.levels.rms), SonicColors.Cyan)
                    MeterRow("Réduction limiteur", (state.levels.limiterGrDb / 12f).coerceIn(0f, 1f), "%.1f dB".format(state.levels.limiterGrDb), if (state.levels.limiterGrDb > 3f) SonicColors.Warning else SonicColors.Success)
                    MeterRow("Réduction compresseur", (state.levels.compressorGrDb / 18f).coerceIn(0f, 1f), "%.1f dB".format(state.levels.compressorGrDb), SonicColors.Violet)
                    StatRow("Corrélation L/R", "%.2f".format(state.levels.correlation), valueColor = if (state.levels.correlation < 0f) SonicColors.Warning else SonicColors.TextPrimary)
                    StatRow("CPU moteur (bloc audio)", "%.1f %% · %.2f ms / bloc".format(state.cpuPercent, state.avgBlockMs))
                    StatRow("Sortie", state.output.label)
                }
            }

            // ------------------------------------------------------------ SMART / MIX live explanation
            if (state.automation == "SMART") {
                SectionCard(title = "SMART en cours", accent = SonicColors.Success) {
                    val d = state.smartDecision
                    if (d == null) {
                        Text("Analyse du signal en cours…", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    } else {
                        Text(d.reason, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Contenu estimé : ${d.content.label}", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                            Text("Confiance ${(d.confidence * 100).roundToInt()} %", style = MaterialTheme.typography.labelSmall, color = SonicColors.Success)
                        }
                    }
                }
            } else if (state.automation == "MIX") {
                SectionCard(title = "MIX en cours", accent = SonicColors.Violet) {
                    Text(
                        "Scène « ${state.mixScene.ifBlank { "—" }} »" + if (state.mixInTransition) " → « ${state.mixNextScene.ifBlank { "—" }} » (${(state.mixProgress * 100).roundToInt()} %)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextPrimary,
                    )
                }
            }

            // ------------------------------------------------------------ Conflicts (short)
            if (state.conflicts.isNotEmpty()) {
                SectionCard(title = "Conflits signalés", subtitle = "Rien n'est modifié sans votre accord", accent = SonicColors.Warning) {
                    for (c in state.conflicts.take(2)) {
                        ConflictRow(c)
                        Spacer(Modifier.height(6.dp))
                    }
                    if (state.conflicts.size > 2) {
                        Text("+ ${state.conflicts.size - 2} autre(s) — voir Diagnostic", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    }
                    OutlinedButton(onClick = { onNavigate(AppScreen.MODES) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Voir et corriger dans Modes / CUSTOM")
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun HeroChip(text: String, color: Color, active: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    Surface(
        color = if (active) color.copy(alpha = 0.18f) else Color(0x99070A12),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (active) color.copy(alpha = 0.7f) else Color(0x22FFFFFF)),
        modifier = Modifier.clickable { onClick() },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun QuickTile(label: String, icon: ImageVector, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SonicColors.Graphite800.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, SonicColors.Outline),
        modifier = modifier.clickable { onClick() },
    ) {
        Column(
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = SonicColors.TextPrimary, maxLines = 1, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun MeterRow(label: String, normalized: Float, valueText: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = color)
        }
        LevelMeter(level = normalized.coerceIn(0f, 1f), color = color)
    }
}

@Composable
fun ConflictRow(conflict: Conflict, action: (@Composable () -> Unit)? = null) {
    val color = when (conflict.severity) {
        Conflict.Severity.INFO -> SonicColors.Blue
        Conflict.Severity.WARNING -> SonicColors.Warning
        Conflict.Severity.RISK -> SonicColors.Danger
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                Text("${conflict.severity.label} · ${conflict.title}", style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.weight(1f))
            }
            Text(conflict.message, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary)
            Text("Suggestion : ${conflict.suggestion}", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
            if (action != null) {
                Spacer(Modifier.height(4.dp))
                action()
            }
        }
    }
}
