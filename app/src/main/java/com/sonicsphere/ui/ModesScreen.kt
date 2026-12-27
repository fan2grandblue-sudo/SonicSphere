package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonicsphere.core.engine.Conflict
import com.sonicsphere.core.engine.ConflictDetector
import com.sonicsphere.core.engine.EffectSpecs
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.modes.ModeCategory
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.ModeSpec
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlin.math.roundToInt

@Composable
fun ModesScreen(hub: EngineHub, state: HubState, notify: (String) -> Unit) {
    val filters = remember { listOf("Toutes") + ModeCategory.entries.map { it.label } }
    var filterName by remember { mutableStateOf("Toutes") }
    var selectedId by remember { mutableStateOf(state.activeMode) }
    var draft by remember {
        mutableStateOf(
            if (state.activeMode == ModeId.CUSTOM) state.customLayers else Modes.spec(state.activeMode).layers
        )
    }
    var saveDialog by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }
    var saveDesc by remember { mutableStateOf("") }
    var addExpanded by remember { mutableStateOf(false) }

    // Follow the base spatial mode when it is selected elsewhere (widget, overlay, profiles...).
    // The base mode is updated even while MIX/SMART runs, so it is followed in every case.
    LaunchedEffect(state.activeMode, state.automation, state.activeProfileId) {
        if (state.activeMode != ModeId.CUSTOM && selectedId != state.activeMode) {
            selectedId = state.activeMode
            draft = Modes.spec(state.activeMode).layers
        } else if (state.activeMode == ModeId.CUSTOM && state.activeProfileId != null && selectedId != ModeId.CUSTOM) {
            selectedId = ModeId.CUSTOM
            draft = state.customLayers
        }
    }
    // When CUSTOM layers change in the engine (apply, profile...), reload the draft.
    LaunchedEffect(state.customLayers) {
        if (selectedId == ModeId.CUSTOM) draft = state.customLayers
    }

    val spec = Modes.spec(selectedId)
    val conflicts = remember(draft) { ConflictDetector.analyze(draft) }
    val categoryFilter = ModeCategory.entries.firstOrNull { it.label == filterName }
    val catalog = remember(filterName) {
        if (categoryFilter == null) Modes.all else Modes.all.filter { it.category == categoryFilter }
    }
    val accent = when (spec.category) {
        ModeCategory.CORE -> SonicColors.TextSecondary
        ModeCategory.SPATIAL -> SonicColors.Blue
        ModeCategory.TONE -> SonicColors.Cyan
        ModeCategory.DYNAMICS -> SonicColors.Warning
        ModeCategory.SPACE -> SonicColors.Violet
        ModeCategory.ADAPTIVE -> SonicColors.Success
    }

    GradientBackground(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipRow(
                        options = filters,
                        selectedIndex = filters.indexOf(filterName).coerceAtLeast(0),
                        onSelect = { filterName = filters[it] },
                    )
                    if (state.automation != "NONE") {
                        InfoBanner(
                            "Automatisation ${state.automation} en cours : choisir un mode de base ne l'arrête pas, ${state.automation} continue de piloter le traitement.",
                            color = SonicColors.Warning,
                        )
                    }
                }
            }

            item(key = "detail_${spec.id.name}") {
                SectionCard(
                    title = spec.name,
                    subtitle = spec.tagline,
                    accent = accent,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillBadge(spec.category.label, accent)
                        if (state.activeMode == spec.id && state.automation == "NONE") {
                            PillBadge(if (state.bypass) "Bypass actif" else "Actif", SonicColors.Success)
                        } else if (state.activeMode == spec.id) {
                            PillBadge("Mode de base (${state.automation} actif)", SonicColors.Success)
                        }
                    }
                    Text(spec.description, style = MaterialTheme.typography.bodyMedium, color = SonicColors.TextPrimary)
                    Text("FONCTIONNEMENT", style = MaterialTheme.typography.labelSmall, color = SonicColors.Blue, fontWeight = FontWeight.SemiBold)
                    Text(spec.howItWorks, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    Text("LIMITES", style = MaterialTheme.typography.labelSmall, color = SonicColors.Warning, fontWeight = FontWeight.SemiBold)
                    Text(spec.limits, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    if (spec.disclaimer != null) {
                        InfoBanner(spec.disclaimer, color = SonicColors.Warning)
                    }

                    Text(
                        if (selectedId == ModeId.CUSTOM) "COUCHES DU PROFIL PERSONNALISÉ (${draft.size})" else "COUCHES DU MODE (${draft.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = SonicColors.Blue,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (draft.isEmpty()) {
                        EmptyHint(
                            if (spec.bypass) "Aucune couche : le signal original est renvoyé tel quel."
                            else "Aucune couche pour l'instant. Ajoutez-en ci-dessous ou copiez un mode existant."
                        )
                    }
                    draft.forEachIndexed { index, layer ->
                        LayerEditor(
                            layer = layer,
                            onChange = { updated ->
                                draft = draft.toMutableList().also { it[index] = updated }
                            },
                            onRemove = { draft = draft.filterIndexed { i, _ -> i != index } },
                        )
                    }

                    if (selectedId == ModeId.CUSTOM) {
                        Box {
                            OutlinedButton(onClick = { addExpanded = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ajouter une couche")
                            }
                            DropdownMenu(expanded = addExpanded, onDismissRequest = { addExpanded = false }) {
                                for (t in EffectType.entries) {
                                    DropdownMenuItem(
                                        text = { Text("${t.label} · ${t.category.label}") },
                                        onClick = {
                                            addExpanded = false
                                            draft = Modes.addLayer(draft, t, 0.5f)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (conflicts.isNotEmpty()) {
                        Text(
                            "CONFLITS DÉTECTÉS (${conflicts.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = SonicColors.Warning,
                            fontWeight = FontWeight.SemiBold,
                        )
                        for (c in conflicts) {
                            ConflictRow(conflict = c) {
                                TextButton(onClick = {
                                    draft = ConflictDetector.applyFix(draft, c)
                                    notify("Correction appliquée au brouillon : ${c.title}")
                                }) { Text("Appliquer la correction") }
                            }
                        }
                    } else if (draft.isNotEmpty()) {
                        InfoBanner("Aucun conflit détecté dans ce brouillon de couches.", color = SonicColors.Success)
                    }

                    Spacer(Modifier.height(2.dp))
                    if (selectedId != ModeId.CUSTOM) {
                        Button(
                            onClick = {
                                hub.selectMode(spec.id)
                                draft = spec.layers
                                // Never imply that the automation stopped: MIX/SMART keeps running.
                                notify(
                                    if (state.automation == "NONE") "Mode « ${spec.name} » appliqué"
                                    else "Mode de base « ${spec.name} » choisi — ${state.automation} reste actif"
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(if (spec.bypass) "Appliquer Original / Bypass" else "Appliquer ce mode") }
                    } else {
                        Button(
                            onClick = {
                                hub.setCustomLayers(draft)
                                notify("Profil personnalisé appliqué")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Appliquer le profil personnalisé") }
                    }
                    OutlinedButton(
                        onClick = {
                            hub.setCustomLayers(draft)
                            selectedId = ModeId.CUSTOM
                            notify("Copié en CUSTOM : ajustez puis appliquez")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Personnaliser (copier en CUSTOM)") }
                    if (selectedId == ModeId.CUSTOM) {
                        OutlinedButton(
                            onClick = { draft = state.customLayers },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Recharger depuis le profil actif") }
                    }
                    OutlinedButton(
                        onClick = {
                            saveName = if (spec.id == ModeId.CUSTOM) (state.activeProfileName ?: "") else spec.name
                            saveDesc = ""
                            saveDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Enregistrer en profil") }
                }
            }

            items(catalog, key = { "mode_${it.id.name}" }) { item ->
                ModeRow(
                    spec = item,
                    selected = item.id == selectedId,
                    // The base mode stays selected while MIX/SMART runs.
                    active = state.activeMode == item.id,
                    onClick = {
                        selectedId = item.id
                        draft = if (item.id == ModeId.CUSTOM) state.customLayers else item.layers
                    },
                )
            }
        }
    }

    if (saveDialog) {
        AlertDialog(
            onDismissRequest = { saveDialog = false },
            title = { Text("Enregistrer en profil") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Le brouillon de couches courant est copié en mode CUSTOM, appliqué, puis enregistré comme profil local.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it.take(60) },
                        label = { Text("Nom du profil") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = saveDesc,
                        onValueChange = { saveDesc = it.take(280) },
                        label = { Text("Description (facultatif)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = saveName.trim().ifEmpty { "Mon profil" }
                    hub.setCustomLayers(draft)
                    hub.post { hub.saveCurrentProfile(clean, saveDesc.trim(), null) }
                    saveDialog = false
                    notify("Profil « $clean » enregistré")
                }) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun ModeRow(spec: ModeSpec, selected: Boolean, active: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = if (selected) SonicColors.Blue.copy(alpha = 0.12f) else SonicColors.Graphite800,
        border = BorderStroke(1.dp, if (selected) SonicColors.Blue.copy(alpha = 0.6f) else SonicColors.Outline),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.name, color = SonicColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
                    if (active) {
                        Spacer(Modifier.width(8.dp))
                        PillBadge("Actif", SonicColors.Success)
                    }
                }
                Text(spec.tagline, color = SonicColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                val cpu = spec.layers.sumOf { it.type.cpuCost }.coerceAtLeast(1)
                Text(
                    "${spec.category.label} · ${spec.layers.size} couche(s) · CPU $cpu",
                    color = SonicColors.TextSecondary.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SonicColors.TextSecondary)
        }
    }
}

@Composable
fun LayerEditor(
    layer: LayerConfig,
    onChange: (LayerConfig) -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SonicColors.Graphite700.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, SonicColors.Outline),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(layer.type.label, color = SonicColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${layer.type.category.label} · ${layer.id}",
                        color = SonicColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = layer.enabled, onCheckedChange = { onChange(layer.copy(enabled = it)) })
                if (onRemove != null) {
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Default.Delete, contentDescription = "Supprimer la couche", tint = SonicColors.TextSecondary)
                    }
                }
            }
            if (layer.enabled) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Intensité (mix)", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    Text("${(layer.mix * 100).roundToInt()} %", style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                }
                Slider(
                    value = layer.mix.coerceIn(0f, 1f),
                    onValueChange = { onChange(layer.copy(mix = it.coerceIn(0f, 1f))) },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Gain relatif", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    Text(formatDb(layer.gainDb.coerceIn(-12f, 12f)), style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                }
                Slider(
                    value = layer.gainDb.coerceIn(-12f, 12f),
                    onValueChange = { onChange(layer.copy(gainDb = it.coerceIn(-12f, 12f))) },
                    valueRange = -12f..12f,
                    modifier = Modifier.fillMaxWidth(),
                )
                val specs = EffectSpecs.specsFor(layer.type)
                for (ps in specs) {
                    val current = (layer.params[ps.key] ?: ps.default).coerceIn(ps.min, ps.max)
                    ParamSliderRow(
                        spec = ps,
                        value = current,
                        onValueChange = { nv ->
                            onChange(layer.copy(params = layer.params + (ps.key to ps.clampSafe(nv))))
                        },
                    )
                }
            } else {
                Text("Couche désactivée (aucun effet appliqué).", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
            }
        }
    }
}

private fun com.sonicsphere.core.engine.ParamSpec.clampSafe(v: Float): Float = if (v.isNaN()) default else v.coerceIn(min, max)
