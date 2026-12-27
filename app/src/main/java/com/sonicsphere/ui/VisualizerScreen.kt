package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState

/**
 * Visualizer screen: choose among the six real-time visualizers, set the
 * default one and the rendering profile. Nothing here alters the audio DSP.
 */
@Composable
fun VisualizerScreen(hub: EngineHub, state: HubState) {
    val defaultKind = VisualizerKind.fromKey(state.defaultVisualizer)
    var selectedKey by remember { mutableStateOf(defaultKind.key) }
    // Follow an external change of the default visualizer (Settings, HTML bridge).
    androidx.compose.runtime.LaunchedEffect(defaultKind.key) { selectedKey = defaultKind.key }
    val selected = VisualizerKind.fromKey(selectedKey)
    val mode = VisualMode.fromKey(state.visualMode)
    val activeLayers = state.layers.filter { it.enabled && it.mix > 0.001f }
    val moving = activeLayers.any { it.type == EffectType.ORBIT_4D || it.type == EffectType.ORBIT_8D || it.type == EffectType.LAYER_16D }

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ------------------------------------------------------------ Visualizer picker
            SectionCard(
                title = "Visualiseur",
                subtitle = "Six rendus temps réel alimentés par le moteur (spectre, forme d'onde, sources, niveaux)",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in VisualizerKind.entries.chunked(2)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            for (kind in row) {
                                val sel = kind == selected
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (sel) SonicColors.Blue.copy(alpha = 0.16f) else SonicColors.Graphite700.copy(alpha = 0.6f),
                                    border = BorderStroke(1.dp, if (sel) SonicColors.Blue.copy(alpha = 0.75f) else SonicColors.Outline),
                                    modifier = Modifier.weight(1f).clickable { selectedKey = kind.key },
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(kind.label, style = MaterialTheme.typography.titleSmall, color = if (sel) SonicColors.Blue else SonicColors.TextPrimary)
                                        Text(kind.tagline, style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary, maxLines = 2)
                                    }
                                }
                            }
                            if (row.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val shape = RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(shape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF0B1222), Color(0xFF04060B)))),
                ) {
                    SonicCoreView(
                        hub = hub,
                        state = state,
                        kind = selected,
                        modifier = Modifier.fillMaxSize(),
                        visualMode = mode,
                        treatmentKey = "${state.activeModeName}|${state.activeProfileId ?: ""}|${state.layers.size}|${state.bypass}",
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(selected.label, style = MaterialTheme.typography.titleSmall, color = SonicColors.TextPrimary)
                    if (selected == defaultKind) {
                        PillBadge("Par défaut", SonicColors.Success)
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SonicColors.Graphite700,
                            border = BorderStroke(1.dp, SonicColors.Outline),
                            modifier = Modifier.clickable { hub.setDefaultVisualizer(selected.key) },
                        ) {
                            Text("Définir par défaut", modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                        }
                    }
                }
            }

            // ------------------------------------------------------------ Rendering profile
            SectionCard(title = "Mode de rendu", subtitle = "Le DSP audio n'est jamais dégradé par ces réglages", accent = SonicColors.Violet) {
                ChipRow(
                    options = VisualMode.entries.map { it.label },
                    selectedIndex = VisualMode.entries.indexOf(mode),
                    onSelect = { hub.setVisualMode(VisualMode.entries[it].key) },
                    accent = SonicColors.Violet,
                )
                Text(mode.detail, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                Text(
                    "Adaptation automatique : si le rendu dépasse ~42 ms par image, le visualiseur passe seul en mode léger (sans toucher au son). Le mode économie d'énergie force aussi le rendu léger.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                if (state.bypass) {
                    InfoBanner(
                        "Bypass actif : le signal original est renvoyé sans traitement. Le spectre affiché est celui du flux non traité ; aucune source spatiale n'est calculée.",
                        color = SonicColors.Warning,
                    )
                } else if (!state.playing) {
                    InfoBanner(
                        "En veille — aucun flux traité. Démarrez la lecture depuis l'accueil pour voir le spectre, la forme d'onde et les sources bouger.",
                        color = SonicColors.Warning,
                    )
                }
            }

            // ------------------------------------------------------------ Real sources & layers
            SectionCard(title = "Sources & couches actives", accent = SonicColors.Violet) {
                val spatialCount = activeLayers.count { it.type.isSpatialStage }
                StatRow("Source sonore", state.sourceKind.label)
                StatRow("Mode", state.activeModeName)
                StatRow("Sources spatiales actives", spatialCount.toString())
                StatRow("Mouvement", if (moving) "Oui (trajectoire en cours)" else "Non (rendu statique)")
                StatRow("Head Tracking appliqué", state.headEffectiveMethod.label)
                if (activeLayers.isEmpty()) {
                    EmptyHint("Aucune couche active : mode Original/Bypass ou profil vide.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (l in activeLayers) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillBadge(l.type.label, sourceColor(l.type))
                                Text(
                                    "intensité ${(l.mix * 100).toInt()} %" + if (l.gainDb != 0f) " · ${formatDb(l.gainDb)}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SonicColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
                InfoBanner(
                    "Les visualiseurs ne créent aucune source artificielle : sans couche spatiale active, Orbital et Sonic Core n'affichent que le noyau et le spectre réels.",
                    color = SonicColors.TextSecondary,
                )
            }

            if (state.automation == "MIX") {
                SectionCard(title = "MIX en cours", accent = SonicColors.Violet) {
                    StatRow("Scène", state.mixScene.ifBlank { "—" })
                    StatRow("Prochaine scène", state.mixNextScene.ifBlank { "—" })
                    StatRow("Transition", if (state.mixInTransition) "Oui (${(state.mixProgress * 100).toInt()} %)" else "Non")
                    LinearProgressIndicator(progress = { state.mixProgress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = SonicColors.Violet, trackColor = SonicColors.Graphite700)
                }
            }
            if (state.automation == "SMART") {
                val d = state.smartDecision
                SectionCard(title = "SMART en cours", accent = SonicColors.Success) {
                    if (d == null) {
                        Text("Analyse en cours…", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    } else {
                        StatRow("Profil choisi", Modes.spec(d.profile).name)
                        StatRow("Contenu estimé", d.content.label)
                        StatRow("Confiance", "${(d.confidence * 100).toInt()} %")
                        Text(d.reason, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    }
                }
            }
        }
    }
}
