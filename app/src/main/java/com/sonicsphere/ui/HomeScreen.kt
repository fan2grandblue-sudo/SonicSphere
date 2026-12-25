package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonicsphere.core.engine.Conflict
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    hub: EngineHub,
    state: HubState,
    onNavigate: (AppScreen) -> Unit,
    notify: (String) -> Unit,
) {
    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ------------------------------------------------------------ Engine status
            SectionCard(title = "Moteur audio", subtitle = state.activeModeName) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Button(
                        onClick = { hub.togglePlay() },
                        shape = CircleShape,
                        modifier = Modifier.size(64.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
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
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(if (state.playing) SonicColors.Success else SonicColors.TextSecondary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (state.playing) "En lecture" else "En pause",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (state.playing) SonicColors.Success else SonicColors.TextPrimary,
                            )
                        }
                        Text(
                            if (state.playing) "Le moteur traite : ${state.sourceKind.label}" else "Aucun flux traité pour l'instant",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.playing) SonicColors.TextSecondary else SonicColors.Warning,
                        )
                        if (state.automation != "NONE") {
                            Spacer(Modifier.height(4.dp))
                            PillBadge(
                                when (state.automation) {
                                    "MIX" -> "MIX · ${state.mixScene}"
                                    "SMART" -> "SMART · ${state.smartDecision?.let { com.sonicsphere.core.modes.Modes.spec(it.profile).name } ?: "analyse…"}"
                                    else -> state.automation
                                },
                                color = if (state.automation == "MIX") SonicColors.Violet else SonicColors.Success,
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatPill("CPU", "%.1f %%".format(state.cpuPercent), modifier = Modifier.weight(1f), valueColor = if (state.cpuPercent > 80f) SonicColors.Danger else SonicColors.TextPrimary)
                    StatPill("Latence est.", "%.0f ms".format(state.output.estimatedLatencyMs), modifier = Modifier.weight(1f))
                    StatPill("Format", "${state.output.sampleRate / 1000} kHz", modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusDot(SonicColors.Cyan)
                    Text(
                        "Sortie : ${state.output.label}" + if (state.output.lowLatencyGranted) " · basse latence accordée" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                }
            }

            // ------------------------------------------------------------ Presets
            val presets = listOf(
                ModeId.CONCERT to "Concert",
                ModeId.CINEMA to "Cinéma",
                ModeId.GAMING to "Gaming",
                ModeId.FOCUS to "Focus",
            )
            SectionCard(
                title = "Préréglages intégrés",
                subtitle = "Concert · Cinéma · Gaming · Focus — chaque préréglage applique un traitement DSP réel",
                accent = SonicColors.Violet,
            ) {
                ChipRow(
                    options = presets.map { it.second },
                    selectedIndex = presets.indexOfFirst { it.first == state.activeMode && state.automation == "NONE" && state.activeProfileId == null },
                    onSelect = { index ->
                        val (id, label) = presets[index]
                        hub.selectMode(id)
                        notify("Préréglage « $label » appliqué")
                    },
                    accent = SonicColors.Violet,
                )
                Text(
                    "Concert : scène large et réverbération de salle. Cinéma : dialogue clair, champ large et dynamique contrôlée. Gaming : repères directionnels (binaural), présence des détails et compression douce, sans réverbération. Focus : voix claires, compression douce et crossfeed, sans mouvement. Couches détaillées et limites dans l'onglet Modes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ Bypass
            SectionCard(
                title = "Bypass A/B",
                subtitle = "Référence : signal original sans aucun traitement",
                accent = if (state.bypass) SonicColors.Warning else SonicColors.Blue,
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (state.bypass) SonicColors.Warning.copy(alpha = 0.14f) else SonicColors.Graphite700,
                    border = BorderStroke(1.dp, if (state.bypass) SonicColors.Warning.copy(alpha = 0.6f) else SonicColors.Outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (state.bypass) "Bypass actif : son original" else "Traitement actif",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (state.bypass) SonicColors.Warning else SonicColors.TextPrimary,
                            )
                            Text(
                                if (state.bypass) "Le graphe DSP est court-circuité (fondu de 5 ms pour éviter les clics)."
                                else "Le signal passe par les couches du mode « ${state.activeModeName} ».",
                                style = MaterialTheme.typography.bodySmall,
                                color = SonicColors.TextSecondary,
                            )
                        }
                        OutlinedButton(onClick = { hub.toggleBypass() }) {
                            Text(if (state.bypass) "Réactiver" else "Bypass")
                        }
                    }
                }
            }

            // ------------------------------------------------------------ Global intensity
            SectionCard(title = "Intensité globale", subtitle = "Bornée : 0–150 % · le volume matériel n'est jamais modifié") {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Intensité des couches", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    Text("${(state.masterIntensity * 100).roundToInt()} %", style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                }
                Slider(
                    value = state.masterIntensity.coerceIn(0f, 1.5f),
                    onValueChange = { hub.setMasterIntensity(it) },
                    valueRange = 0f..1.5f,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Gain master", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    Text(formatDb(state.masterGainDb), style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                }
                Slider(
                    value = state.masterGainDb.coerceIn(-12f, 12f),
                    onValueChange = { hub.setMasterGainDb(it) },
                    valueRange = -12f..12f,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Le limiteur de sécurité reste actif en permanence (plafond ≤ 98 %).",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ MIX / SMART quick access
            SectionCard(title = "Automatisation", subtitle = "MIX suit vos règles · SMART analyse le signal") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    val mixOn = state.automation == "MIX"
                    Button(
                        onClick = { if (mixOn) hub.stopMix() else hub.startMix() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (mixOn) SonicColors.Violet else SonicColors.Graphite700,
                            contentColor = if (mixOn) Color.White else SonicColors.TextPrimary,
                        ),
                    ) { Text(if (mixOn) "Arrêter MIX" else "Démarrer MIX") }
                    val smartOn = state.automation == "SMART"
                    Button(
                        onClick = { if (smartOn) hub.stopSmart() else hub.startSmart() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (smartOn) SonicColors.Success else SonicColors.Graphite700,
                            contentColor = if (smartOn) Color(0xFF04140F) else SonicColors.TextPrimary,
                        ),
                    ) { Text(if (smartOn) "Arrêter SMART" else "Démarrer SMART") }
                }
                if (state.automation == "MIX") {
                    Text(
                        "MIX · ${state.mixScene.ifBlank { "—" }}" + if (state.mixInTransition) " → ${state.mixNextScene.ifBlank { "—" }} (${(state.mixProgress * 100).roundToInt()} %)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.Violet,
                    )
                }
                if (state.automation == "SMART") {
                    val d = state.smartDecision
                    Text(
                        if (d == null) "SMART · analyse en cours…" else "SMART · ${d.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.Success,
                    )
                }
            }

            // ------------------------------------------------------------ Live visualizer preview
            SectionCard(title = "Visualisation temps réel", subtitle = "Sphère, sources et spectre issus du moteur") {
                SpatialVisualizer(
                    hub = hub,
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    compact = true,
                    active = state.playing,
                    playing = state.playing,
                    lowPower = state.energyMode,
                )
                if (state.layers.none { it.enabled && it.mix > 0.001f }) {
                    EmptyHint("Aucune source spatiale active (bypass ou couches désactivées).")
                }
                OutlinedButton(onClick = { onNavigate(AppScreen.VISUALIZER) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Ouvrir le visualiseur complet")
                }
            }

            // ------------------------------------------------------------ Meters
            SectionCard(title = "Niveaux & garde-fous", subtitle = "Mesures réelles de la sortie du moteur") {
                MeterRow("Crête de sortie", state.levels.peak, "%.2f".format(state.levels.peak), SonicColors.Blue)
                MeterRow("RMS de sortie", state.levels.rms * 3f, "%.3f".format(state.levels.rms), SonicColors.Cyan)
                MeterRow("Réduction limiteur", (state.levels.limiterGrDb / 12f).coerceIn(0f, 1f), "%.1f dB".format(state.levels.limiterGrDb), if (state.levels.limiterGrDb > 3f) SonicColors.Warning else SonicColors.Success)
                MeterRow("Réduction compresseur", (state.levels.compressorGrDb / 18f).coerceIn(0f, 1f), "%.1f dB".format(state.levels.compressorGrDb), SonicColors.Violet)
                StatRow("Corrélation L/R", "%.2f".format(state.levels.correlation), valueColor = if (state.levels.correlation < 0f) SonicColors.Warning else SonicColors.TextPrimary)
            }

            // ------------------------------------------------------------ Conflicts
            if (state.conflicts.isNotEmpty()) {
                SectionCard(title = "Conflits signalés", subtitle = "Rien n'est modifié sans votre accord", accent = SonicColors.Warning) {
                    for (c in state.conflicts) {
                        ConflictRow(c)
                    }
                    OutlinedButton(onClick = { onNavigate(AppScreen.MODES) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Voir et corriger dans Modes / CUSTOM")
                    }
                }
            }

            // ------------------------------------------------------------ Active layers
            SectionCard(title = "Couches actives", subtitle = "Graphe DSP effectivement appliqué") {
                val active = state.layers.filter { it.enabled && it.mix > 0.001f }
                if (active.isEmpty()) {
                    EmptyHint("Aucune couche active : le signal original est renvoyé.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (l in active) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillBadge(l.type.label, sourceColor(l.type))
                                Text("${(l.mix * 100).roundToInt()} %", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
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
