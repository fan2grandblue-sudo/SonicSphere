package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sonicsphere.core.engine.EffectSpecs
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.mix.MixConfig
import com.sonicsphere.core.mix.MixEngine
import com.sonicsphere.core.mix.MixScene
import com.sonicsphere.core.mix.MixTempo
import com.sonicsphere.core.mix.TransitionCurve
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixScreen(hub: EngineHub, state: HubState, notify: (String) -> Unit) {
    var cfg by remember { mutableStateOf(MixConfig()) }
    val push: (MixConfig) -> Unit = { next ->
        cfg = next
        hub.updateMixConfig(next)
    }
    var history by remember { mutableStateOf(hub.mix.history) }
    var addLayerMenuScene by remember { mutableStateOf(-1) }
    val running = state.automation == "MIX"

    LaunchedEffect(state.automation, state.mixScene, state.mixInTransition, state.mixLocked, state.mixPaused) {
        history = hub.mix.history
    }
    LaunchedEffect(state.automation) {
        while (isActive) {
            if (state.automation == "MIX") history = hub.mix.history
            delay(700)
        }
    }

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ------------------------------------------------------------ Status & transport
            SectionCard(title = "MIX — évolution automatique", subtitle = "Scènes, tempo, imprévisibilité configurés par vous", accent = SonicColors.Violet) {
                InfoBanner(
                    "MIX fait évoluer les couches selon VOS règles (scènes, durées, tempo, imprévisibilité) sans analyser le contenu sonore. SMART, à l'inverse, analyse le signal pour décider.",
                    color = SonicColors.Violet,
                )
                if (running) {
                    StatRow("Scène en cours", state.mixScene.ifBlank { "—" }, valueColor = SonicColors.Violet)
                    StatRow("Prochaine scène", state.mixNextScene.ifBlank { "—" })
                    StatRow("État", if (state.mixPaused) "En pause" else if (state.mixLocked) "Verrouillée" else "En cours")
                    if (state.mixInTransition) {
                        Text(
                            "Transition en cours… ${(state.mixProgress * 100).roundToInt()} % (courbe : ${cfg.curve.label})",
                            style = MaterialTheme.typography.bodySmall,
                            color = SonicColors.TextSecondary,
                        )
                        LinearProgressIndicator(
                            progress = { state.mixProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = SonicColors.Violet,
                            trackColor = SonicColors.Graphite700,
                        )
                    } else {
                        Text(
                            "Scène stable : l'intensité évolue doucement de ${(cfg.intensityMin * 100).roundToInt()} % à ${(cfg.intensityMax * 100).roundToInt()} % avant le prochain changement.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SonicColors.TextSecondary,
                        )
                    }
                } else {
                    Text(
                        "MIX est arrêté. Le mode statique « ${state.activeModeName} » reste appliqué.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (running) {
                                hub.stopMix()
                                notify("MIX arrêté")
                            } else {
                                hub.updateMixConfig(cfg)
                                hub.startMix()
                                notify("MIX démarré")
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (running) SonicColors.Danger else SonicColors.Violet,
                            contentColor = Color.White,
                        ),
                    ) { Text(if (running) "Arrêter MIX" else "Démarrer MIX") }
                    OutlinedButton(
                        onClick = { hub.pauseMix(!state.mixPaused) },
                        enabled = running,
                        modifier = Modifier.weight(1f),
                    ) { Text(if (state.mixPaused) "Reprendre" else "Pause") }
                }
                OutlinedButton(
                    onClick = { hub.lockMix(!state.mixLocked) },
                    enabled = running,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (state.mixLocked) "Déverrouiller la scène" else "Verrouiller la scène en cours") }
            }

            // ------------------------------------------------------------ Rules
            SectionCard(title = "Règles d'évolution", accent = SonicColors.Blue) {
                Text("TEMPO", style = MaterialTheme.typography.labelSmall, color = SonicColors.Blue)
                ChipRow(
                    options = MixTempo.entries.map { it.label },
                    selectedIndex = MixTempo.entries.indexOf(cfg.tempo),
                    onSelect = { push(cfg.copy(tempo = MixTempo.entries[it])) },
                )
                Text(
                    "Stable ×${MixTempo.STABLE.dwellScale} · Équilibré ×1 · Dynamique ×${MixTempo.DYNAMIC.dwellScale} · Expérimental ×${MixTempo.EXPERIMENTAL.dwellScale} (durées et aléa)",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                Text("COURBE DE TRANSITION", style = MaterialTheme.typography.labelSmall, color = SonicColors.Blue)
                ChipRow(
                    options = TransitionCurve.entries.map { it.label },
                    selectedIndex = TransitionCurve.entries.indexOf(cfg.curve),
                    onSelect = { push(cfg.copy(curve = TransitionCurve.entries[it])) },
                )
                RuleSlider(
                    label = "Durée minimale entre deux changements",
                    valueText = "%.0f s".format(cfg.minDwellMs / 1000f),
                    value = (cfg.minDwellMs / 1000f).coerceIn(2f, 60f),
                    range = 2f..60f,
                    onChange = { push(cfg.copy(minDwellMs = (it * 1000f).toLong().coerceIn(1000L, 120_000L))) },
                )
                RuleSlider(
                    label = "Durée du fondu enchaîné",
                    valueText = "%.1f s".format(cfg.transitionMs / 1000f),
                    value = (cfg.transitionMs / 1000f).coerceIn(0.3f, 10f),
                    range = 0.3f..10f,
                    onChange = { push(cfg.copy(transitionMs = (it * 1000f).toLong().coerceIn(250L, 15_000L))) },
                )
                RuleSlider(
                    label = "Intensité minimale",
                    valueText = "${(cfg.intensityMin * 100).roundToInt()} %",
                    value = cfg.intensityMin.coerceIn(0f, 1f),
                    range = 0f..1f,
                    onChange = { push(cfg.copy(intensityMin = it.coerceAtMost(cfg.intensityMax))) },
                )
                RuleSlider(
                    label = "Intensité maximale",
                    valueText = "${(cfg.intensityMax * 100).roundToInt()} %",
                    value = cfg.intensityMax.coerceIn(0f, 1f),
                    range = 0f..1f,
                    onChange = { push(cfg.copy(intensityMax = it.coerceAtLeast(cfg.intensityMin))) },
                )
                RuleSlider(
                    label = "Imprévisibilité (probabilité de sauter une scène)",
                    valueText = "${(cfg.unpredictability * 100).roundToInt()} %",
                    value = cfg.unpredictability.coerceIn(0f, 1f),
                    range = 0f..1f,
                    onChange = { push(cfg.copy(unpredictability = it)) },
                )
                ToggleRow(
                    title = "Boucler après la dernière scène",
                    subtitle = "Si désactivé, MIX s'arrête sur la dernière scène.",
                    checked = cfg.loop,
                    onCheckedChange = { push(cfg.copy(loop = it)) },
                )
                Text("TYPES DE COUCHES AUTORISÉS DANS MIX", style = MaterialTheme.typography.labelSmall, color = SonicColors.Blue)
                MultiChipRow(
                    options = EffectType.entries.map { it.label },
                    selectedIndices = EffectType.entries.mapIndexedNotNull { i, t -> if (t in cfg.allowedTypes) i else null }.toSet(),
                    onToggle = { index ->
                        val type = EffectType.entries[index]
                        val next = if (type in cfg.allowedTypes) cfg.allowedTypes - type else cfg.allowedTypes + type
                        if (next.isEmpty()) {
                            notify("Gardez au moins un type autorisé.")
                        } else {
                            push(cfg.copy(allowedTypes = next, forbiddenTypes = cfg.forbiddenTypes - type))
                        }
                    },
                    accent = SonicColors.Violet,
                )
                Text(
                    "Types actifs : ${EffectType.entries.count { it in cfg.allowedTypes }} / ${EffectType.entries.size}. Les scènes ne peuvent utiliser que ces types.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ Scenes
            SectionCard(title = "Scènes (${cfg.scenes.size}/${MixEngine.MAX_SCENES})", subtitle = "Chaque scène combine au plus une couche par type", accent = SonicColors.Cyan) {
                cfg.scenes.forEachIndexed { index, scene ->
                    MixSceneEditor(
                        index = index,
                        scene = scene,
                        canDelete = cfg.scenes.size > 1,
                        running = running,
                        menuOpen = addLayerMenuScene == index,
                        onMenuOpenChange = { open -> addLayerMenuScene = if (open) index else -1 },
                        onRename = { newName ->
                            push(cfg.copy(scenes = cfg.scenes.toMutableList().also { list -> list[index] = scene.copy(name = newName.take(40)) }))
                        },
                        onLayerMix = { layerIndex, mix ->
                            val layers = scene.layers.toMutableList()
                            layers[layerIndex] = layers[layerIndex].copy(mix = mix.coerceIn(0f, 1f))
                            push(cfg.copy(scenes = cfg.scenes.toMutableList().also { list -> list[index] = scene.copy(layers = layers) }))
                        },
                        onAddLayer = { type ->
                            addLayerMenuScene = -1
                            val layers = Modes.addLayer(scene.layers, type, 0.5f)
                            push(cfg.copy(scenes = cfg.scenes.toMutableList().also { list -> list[index] = scene.copy(layers = layers) }))
                        },
                        onRemoveLayer = { layerIndex ->
                            val layers = scene.layers.filterIndexed { i, _ -> i != layerIndex }
                            push(cfg.copy(scenes = cfg.scenes.toMutableList().also { list -> list[index] = scene.copy(layers = layers) }))
                        },
                        onDelete = {
                            push(cfg.copy(scenes = cfg.scenes.filterIndexed { i, _ -> i != index }))
                        },
                        onForce = { hub.forceMixScene(index) },
                    )
                }
                if (cfg.scenes.size < MixEngine.MAX_SCENES) {
                    OutlinedButton(
                        onClick = {
                            val n = cfg.scenes.size + 1
                            val layer = LayerConfig(
                                id = "scene_${n}_spatial",
                                type = EffectType.SPATIAL_3D,
                                mix = 0.5f,
                                params = EffectSpecs.defaults(EffectType.SPATIAL_3D),
                            )
                            push(cfg.copy(scenes = cfg.scenes + MixScene("Scène $n", listOf(layer))))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ajouter une scène")
                    }
                }
                Text(
                    "Anti-oscillation : jamais deux fois la même scène, retour à la scène précédente évité, durée minimale respectée. Les transitions interpolent paramètres et intensités sans coupure.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ History
            SectionCard(title = "Historique MIX", subtitle = "50 derniers événements", accent = SonicColors.Success) {
                if (history.isEmpty()) {
                    EmptyHint("Aucun événement pour l'instant. Démarrez MIX pour voir les transitions.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (ev in history.reversed().take(12)) {
                            Surface(shape = RoundedCornerShape(12.dp), color = SonicColors.Graphite700.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                    Text("${ev.from} → ${ev.to}", style = MaterialTheme.typography.titleSmall, color = SonicColors.TextPrimary)
                                    Text(ev.reason, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                                }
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
private fun RuleSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MixSceneEditor(
    index: Int,
    scene: MixScene,
    canDelete: Boolean,
    running: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onRename: (String) -> Unit,
    onLayerMix: (Int, Float) -> Unit,
    onAddLayer: (EffectType) -> Unit,
    onRemoveLayer: (Int) -> Unit,
    onDelete: () -> Unit,
    onForce: () -> Unit,
) {
    var name by remember(scene.name) { mutableStateOf(scene.name) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SonicColors.Graphite700.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, SonicColors.Outline),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PillBadge("Scène ${index + 1}", SonicColors.Cyan)
                Spacer(Modifier.width(8.dp))
                if (canDelete) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Supprimer la scène", tint = SonicColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = onForce, enabled = running) { Text("Retour manuel", style = MaterialTheme.typography.labelMedium) }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40); onRename(it) },
                label = { Text("Nom de la scène") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (scene.layers.isEmpty()) {
                Text("Scène vide : pendant cette scène, le signal original est entendu.", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
            }
            scene.layers.forEachIndexed { layerIndex, layer ->
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(layer.type.label, style = MaterialTheme.typography.titleSmall, color = SonicColors.TextPrimary, modifier = Modifier.weight(1f))
                        Text("${(layer.mix * 100).roundToInt()} %", style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                        IconButton(onClick = { onRemoveLayer(layerIndex) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Retirer la couche", tint = SonicColors.TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                    Slider(
                        value = layer.mix.coerceIn(0f, 1f),
                        onValueChange = { onLayerMix(layerIndex, it) },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            val used = scene.layers.map { it.type }.toSet()
            Box {
                OutlinedButton(onClick = { onMenuOpenChange(true) }, enabled = used.size < EffectType.entries.size) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ajouter une couche", style = MaterialTheme.typography.labelMedium)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpenChange(false) }) {
                    for (t in EffectType.entries) {
                        if (t in used) continue
                        DropdownMenuItem(
                            text = { Text("${t.label} · ${t.category.label}") },
                            onClick = { onAddLayer(t) },
                        )
                    }
                }
            }
        }
    }
}
