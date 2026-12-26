package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonicsphere.core.studio.BassMode
import com.sonicsphere.core.studio.ClarityMode
import com.sonicsphere.core.studio.EqPresets
import com.sonicsphere.core.studio.StudioState
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlin.math.roundToInt

/**
 * Studio: graphic 10-band EQ, Bass Engine, Clarity Engine, A/B comparison and
 * save-as-profile. Every control maps to real DSP layers applied via CUSTOM.
 */
@Composable
fun StudioScreen(hub: EngineHub, state: HubState, notify: (String) -> Unit) {
    // Session Studio possédée et persistée par EngineHub (sauvegarde automatique) :
    // le tab retrouve les mêmes réglages et l'application redémarre avec eux.
    var studio by remember(state.studio) { mutableStateOf(state.studio) }
    LaunchedEffect(studio) {
        if (studio != state.studio) hub.setStudio(studio)
    }
    var saveDialog by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("Mon réglage Studio") }

    fun apply(notifyMsg: String? = null) {
        hub.applyStudio(studio.toLayers(), null)
        notify(notifyMsg ?: "Studio appliqué : ${studio.summary()}")
    }

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            InfoBanner(
                "Le Studio construit un vrai jeu de couches DSP (EQ 10 bandes, Bass Engine, Clarté) appliqué en mode CUSTOM. Chaque réglage correspond à un filtre réel du moteur ; aucune simulation.",
                color = SonicColors.TextSecondary,
            )

            // ------------------------------------------------------------ Equaliser
            SectionCard(
                title = "Égaliseur graphique",
                subtitle = "10 bandes · 31 Hz – 16 kHz · gains limités à ±9 dB",
                accent = SonicColors.Cyan,
            ) {
                ToggleRow(
                    title = "Égaliseur actif",
                    subtitle = "Si désactivé, les bandes sont conservées mais aucun filtre EQ n'est appliqué.",
                    checked = studio.eqEnabled,
                    onCheckedChange = { studio = studio.copy(eqEnabled = it) },
                )
                val presetIndex = EqPresets.presets.indexOfFirst { (_, bands) ->
                    bands.size == studio.eqBands.size && bands.indices.all { kotlin.math.abs(bands[it] - studio.eqBands[it]) < 0.05f }
                }
                ChipRow(
                    options = EqPresets.presets.map { it.first },
                    selectedIndex = presetIndex,
                    onSelect = { idx ->
                        studio = studio.copy(eqBands = EqPresets.presets[idx].second, eqEnabled = true)
                    },
                    accent = SonicColors.Cyan,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    for (i in 0 until StudioState.EQ_BANDS) {
                        val value = studio.eqBands.getOrElse(i) { 0f }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                (if (value > 0f) "+" else "") + "%.1f".format(value),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (kotlin.math.abs(value) < 0.05f) SonicColors.TextSecondary else SonicColors.Cyan,
                                fontSize = 9.sp,
                                maxLines = 1,
                            )
                            Box(
                                modifier = Modifier.width(26.dp).height(128.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Slider(
                                    value = value.coerceIn(-StudioState.MAX_EQ_GAIN_DB, StudioState.MAX_EQ_GAIN_DB),
                                    onValueChange = { v ->
                                        studio = studio.copy(
                                            eqBands = studio.eqBands.toMutableList().also { it[i] = (v * 10f).roundToInt() / 10f },
                                        )
                                    },
                                    valueRange = -StudioState.MAX_EQ_GAIN_DB..StudioState.MAX_EQ_GAIN_DB,
                                    // requiredWidth: la piste fait 120 dp même dans une colonne de 34 dp,
                                    // puis la rotation -90° la rend verticale (curseur tactile de 48 dp de large).
                                    modifier = Modifier.requiredWidth(120.dp).rotate(-90f),
                                )
                            }
                            Text(
                                StudioState.EQ_FREQS[i],
                                style = MaterialTheme.typography.labelSmall,
                                color = SonicColors.TextSecondary,
                                fontSize = 9.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Text(
                    "Chaque bande est un filtre biquad (pic) en cascade. Les gains sont cumulés puis bornés à ±12 dB dans le moteur ; le Studio limite déjà la saisie à ±9 dB pour éviter les corrections excessives.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { studio = studio.copy(eqBands = List(StudioState.EQ_BANDS) { 0f }) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Réinitialiser l'EQ") }
                }
            }

            // ------------------------------------------------------------ Bass Engine
            SectionCard(
                title = "Bass Engine",
                subtitle = "Bass Boost, Bass Enhancement, Adaptive Bass — sans saturation",
                accent = SonicColors.Violet,
            ) {
                ChipRow(
                    options = BassMode.entries.map { it.label },
                    selectedIndex = BassMode.entries.indexOf(studio.bassMode),
                    onSelect = { studio = studio.copy(bassMode = BassMode.entries[it]) },
                    accent = SonicColors.Violet,
                )
                Text(studio.bassMode.detail, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                StudioSlider(
                    label = "Intensité",
                    valueText = "${(studio.bassIntensity * 100).roundToInt()} %",
                    value = studio.bassIntensity,
                    range = 0f..1f,
                    enabled = studio.bassMode != BassMode.OFF,
                    onChange = { studio = studio.copy(bassIntensity = it) },
                )
                if (studio.bassMode == BassMode.BOOST || studio.bassMode == BassMode.ENHANCE) {
                    StudioSlider(
                        label = "Profondeur (renfort max à 90 Hz)",
                        valueText = "%.1f dB".format(studio.bassDepth),
                        value = studio.bassDepth,
                        range = 0f..StudioState.MAX_BASS_DB,
                        onChange = { studio = studio.copy(bassDepth = it) },
                    )
                } else if (studio.bassMode == BassMode.ADAPTIVE) {
                    StudioSlider(
                        label = "Renfort max",
                        valueText = "%.1f dB".format(studio.bassDepth),
                        value = studio.bassDepth,
                        range = 0f..StudioState.MAX_BASS_DB,
                        onChange = { studio = studio.copy(bassDepth = it) },
                    )
                }
                if (studio.bassMode == BassMode.ENHANCE) {
                    StudioSlider(
                        label = "Harmoniques (petits haut-parleurs)",
                        valueText = "${(studio.bassHarmonics * 100).roundToInt()} %",
                        value = studio.bassHarmonics,
                        range = 0f..1f,
                        onChange = { studio = studio.copy(bassHarmonics = it) },
                    )
                }
                Text(
                    "Prévention de la saturation : renfort borné à +9 dB dans le moteur, intensité appliquée à la couche, limiteur de sortie global toujours actif (plafond 0,97). L'adaptation au périphérique suit la route audio détectée (casque, haut-parleur, Bluetooth), pas une mesure du modèle exact.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ Clarity
            SectionCard(
                title = "Clarté audio",
                subtitle = "Présence vocale, dialogues, réduction de l'agressivité",
                accent = SonicColors.Success,
            ) {
                ChipRow(
                    options = ClarityMode.entries.map { it.label },
                    selectedIndex = ClarityMode.entries.indexOf(studio.clarityMode),
                    onSelect = { studio = studio.copy(clarityMode = ClarityMode.entries[it]) },
                    accent = SonicColors.Success,
                )
                Text(studio.clarityMode.detail, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                StudioSlider(
                    label = "Intensité",
                    valueText = "${(studio.clarityIntensity * 100).roundToInt()} %",
                    value = studio.clarityIntensity,
                    range = 0f..1f,
                    enabled = studio.clarityMode != ClarityMode.OFF,
                    onChange = { studio = studio.copy(clarityIntensity = it) },
                )
                if (studio.clarityMode != ClarityMode.OFF) {
                    StudioSlider(
                        label = if (studio.clarityMode == ClarityMode.VOCAL) "Présence vocale" else "Intelligibilité",
                        valueText = if (studio.clarityMode == ClarityMode.VOCAL) "%.1f dB".format(studio.clarityPresence) else "${((studio.clarityPresence / StudioState.MAX_CLARITY_PRESENCE_DB).coerceIn(0f, 1f) * 100).roundToInt()} %",
                        value = studio.clarityPresence,
                        range = 0f..StudioState.MAX_CLARITY_PRESENCE_DB,
                        onChange = { studio = studio.copy(clarityPresence = it) },
                    )
                }
                if (studio.clarityMode == ClarityMode.VOCAL) {
                    StudioSlider(
                        label = "Anti-agressivité (≈ 6,5 kHz)",
                        valueText = "${(studio.clarityDeharsh * 100).roundToInt()} %",
                        value = studio.clarityDeharsh,
                        range = 0f..1f,
                        onChange = { studio = studio.copy(clarityDeharsh = it) },
                    )
                }
                Text(
                    "Traitement réel : Vocal Clarity agit vers 2,8 kHz (présence), 180–250 Hz (chaleur) et 6,5 kHz (anti-agressivité) ; Dialogue privilégie 2–4 kHz, allège les basses et ajoute une chaleur légère. Aucune séparation physique voix/musique.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ Apply / save
            SectionCard(title = "Appliquer", subtitle = "Résumé : ${studio.summary()}", accent = SonicColors.Blue) {
                val layerCount = studio.toLayers().size
                Text(
                    if (layerCount == 0) "Aucun traitement actif : « Appliquer » renverra le mode CUSTOM vide (signal original)."
                    else "$layerCount couche(s) seront appliquées en mode CUSTOM : ${studio.toLayers().joinToString(", ") { it.type.label }}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { apply() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = SonicColors.Blue, contentColor = Color(0xFF04121C)),
                    ) { Text("Appliquer au moteur", fontWeight = FontWeight.SemiBold) }
                    OutlinedButton(
                        onClick = { saveDialog = true },
                        modifier = Modifier.weight(1f),
                    ) { Text("Sauvegarder en profil") }
                }
                if (state.activeModeName.contains("CUSTOM", ignoreCase = true)) {
                    Text("Mode CUSTOM actif — les réglages appliqués sont ceux du dernier « Appliquer ».", style = MaterialTheme.typography.labelSmall, color = SonicColors.Success)
                }
            }

            // ------------------------------------------------------------ A/B comparison
            SectionCard(
                title = "Comparaison A/B",
                subtitle = "Deux empreintes du traitement réel, bascule immédiate sans couper la lecture",
                accent = SonicColors.Warning,
            ) {
                Text(
                    "« Mémoriser » enregistre les couches réellement appliquées à cet instant (mode, profil, Studio, MIX ou SMART en cours). « Écouter » recharge l'empreinte dans le moteur en mode CUSTOM : le son change immédiatement, la lecture continue.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AbButton("Mémoriser A", false, Modifier.weight(1f)) { hub.abCapture("A"); notify("Empreinte A mémorisée") }
                    AbButton(if (state.abStoredA) "Écouter A" else "A vide", state.abActiveSlot == "A", Modifier.weight(1f), enabled = state.abStoredA) { hub.abApply("A") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AbButton("Mémoriser B", false, Modifier.weight(1f)) { hub.abCapture("B"); notify("Empreinte B mémorisée") }
                    AbButton(if (state.abStoredB) "Écouter B" else "B vide", state.abActiveSlot == "B", Modifier.weight(1f), enabled = state.abStoredB) { hub.abApply("B") }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Empreintes : A ${if (state.abStoredA) "prête" else "vide"} · B ${if (state.abStoredB) "prête" else "vide"}", style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary)
                    if (state.abActiveSlot.isNotBlank()) PillBadge("Écoute ${state.abActiveSlot}", SonicColors.Warning)
                }
                Spacer(Modifier.height(4.dp))
                Text("Effets actuellement appliqués", style = MaterialTheme.typography.titleSmall, color = SonicColors.TextPrimary)
                val active = state.layers.filter { it.enabled && it.mix > 0.001f }
                if (active.isEmpty()) {
                    EmptyHint("Aucun effet actif : signal original (bypass ou couches désactivées).")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (l in active) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillBadge(l.type.label, sourceColor(l.type))
                                Text(
                                    "${(l.mix * 100).roundToInt()} %" + if (l.gainDb != 0f) " · ${formatDb(l.gainDb)}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SonicColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    if (saveDialog) {
        AlertDialog(
            onDismissRequest = { saveDialog = false },
            title = { Text("Enregistrer le Studio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Le réglage courant est appliqué puis enregistré comme profil personnalisable (${studio.summary()}).", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it.take(60) },
                        label = { Text("Nom du profil") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = saveName.trim().ifBlank { "Mon réglage Studio" }
                        hub.applyStudio(studio.toLayers(), name)
                        saveDialog = false
                        notify("Profil « $name » enregistré")
                    },
                ) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun StudioSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    enabled: Boolean = true,
) {
    Column {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = if (enabled) SonicColors.TextSecondary else SonicColors.TextSecondary.copy(alpha = 0.5f))
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = if (enabled) SonicColors.Cyan else SonicColors.TextSecondary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AbButton(text: String, active: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) SonicColors.Warning.copy(alpha = 0.20f) else SonicColors.Graphite700,
        border = BorderStroke(1.dp, if (active) SonicColors.Warning else SonicColors.Outline),
        modifier = modifier.clickable(enabled = enabled) { onClick() },
    ) {
        Box(Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    !enabled -> SonicColors.TextSecondary.copy(alpha = 0.55f)
                    active -> SonicColors.Warning
                    else -> SonicColors.TextPrimary
                },
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
