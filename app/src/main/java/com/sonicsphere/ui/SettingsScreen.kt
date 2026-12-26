package com.sonicsphere.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState

/**
 * Settings: appearance (accent, default visualizer), performance, help,
 * reset and privacy. Device-related controls live in the Devices tab.
 */
@Composable
fun SettingsScreen(hub: EngineHub, state: HubState, notify: (String) -> Unit, onNavigate: (AppScreen) -> Unit) {
    val context = LocalContext.current
    var hasNotif by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= 33) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true,
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotif = granted
        notify(if (granted) "Notifications autorisées" else "Notifications refusées : le service reste actif, sans notification visible")
    }
    var confirmReset by remember { mutableStateOf(false) }

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ------------------------------------------------------------ Appearance
            SectionCard(title = "Apparence", subtitle = "Identité sombre, accents lumineux personnalisables", accent = SonicColors.Blue) {
                Text("Couleur d'accent", style = MaterialTheme.typography.titleSmall, color = SonicColors.TextPrimary)
                val current = AccentTheme.fromKey(state.accentKey)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    for (theme in AccentTheme.entries) {
                        val selected = theme == current
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).clickable { hub.setAccent(theme.key) }.padding(vertical = 8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Brush.sweepGradient(listOf(theme.primary, theme.secondary, theme.primary)))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) Color.White else Color(0x44FFFFFF), CircleShape),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(theme.label, style = MaterialTheme.typography.labelSmall, color = if (selected) theme.primary else SonicColors.TextSecondary, maxLines = 2)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("Visualiseur par défaut", style = MaterialTheme.typography.titleSmall, color = SonicColors.TextPrimary)
                val kinds = VisualizerKind.entries
                val defaultIdx = kinds.indexOfFirst { it.key == state.defaultVisualizer }.coerceAtLeast(0)
                ChipRow(
                    options = kinds.map { it.label },
                    selectedIndex = defaultIdx,
                    onSelect = { hub.setDefaultVisualizer(kinds[it].key) },
                )
                Text(
                    "Le visuel d'accueil reste toujours le Sonic Core ; ce choix est le visualiseur proposé par défaut dans l'onglet Visualiseur.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ Performance
            SectionCard(title = "Performance & batterie", subtitle = "Le DSP audio n'est jamais dégradé", accent = SonicColors.Cyan) {
                ToggleRow(
                    title = "Mode économie d'énergie",
                    subtitle = "Réduit la fréquence de publication de l'état (5 Hz) et allège les visualiseurs. Le capteur d'orientation reste arrêté hors lecture. Le DSP reste identique.",
                    checked = state.energyMode,
                    onCheckedChange = { hub.setEnergyMode(it) },
                )
                Text(
                    "Le rendu visuel s'adapte aussi seul : si une image dépasse ~42 ms, le visualiseur passe en mode léger. Les tampons d'analyse (spectre, forme d'onde, sources) sont copiés sans verrou et ne bloquent jamais le thread audio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                StatRow("CPU moteur (bloc audio)", "%.1f %% · %.2f ms".format(state.cpuPercent, state.avgBlockMs))
            }

            // ------------------------------------------------------------ Notifications & widget
            SectionCard(title = "Notifications & widgets", accent = SonicColors.Cyan) {
                StatRow("Permission notifications", if (hasNotif) "Accordée" else "Non accordée", valueColor = if (hasNotif) SonicColors.Success else SonicColors.Warning)
                if (!hasNotif) {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else notify("Aucune permission requise avant Android 13.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Autoriser les notifications") }
                }
                Text(
                    "La notification du service indique le mode réel (ou « Bypass actif ») et propose Pause, Bypass et Arrêter. Sans permission, le service fonctionne quand même.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                InfoBanner(
                    "Deux widgets d'écran d'accueil : compact (2×1) et étendu (4×2). Ajoutez-les depuis le lanceur Android (appui long → Widgets → Sonic Sphere). Limite Android : rafraîchissement périodique ≥ 30 min, les boutons actualisent immédiatement.",
                    color = SonicColors.Cyan,
                )
            }

            // ------------------------------------------------------------ Help & tutorial
            SectionCard(title = "Aide & découverte", subtitle = "Comprendre chaque fonction et ses limites", accent = SonicColors.Violet) {
                OutlinedButton(onClick = { onNavigate(AppScreen.DISCOVER) }, modifier = Modifier.fillMaxWidth()) { Text("Découvrir Sonic Sphere") }
                OutlinedButton(onClick = { onNavigate(AppScreen.GUIDE) }, modifier = Modifier.fillMaxWidth()) { Text("Guide des fonctionnalités") }
                OutlinedButton(onClick = { hub.replayTutorial() }, modifier = Modifier.fillMaxWidth()) { Text("Rejouer le tutoriel de première utilisation") }
                OutlinedButton(onClick = { onNavigate(AppScreen.DIAGNOSTICS) }, modifier = Modifier.fillMaxWidth()) { Text("Diagnostic (capacités & mesures)") }
            }

            // ------------------------------------------------------------ Reset
            SectionCard(title = "Réinitialisation", accent = SonicColors.Warning) {
                Text(
                    "Remet à zéro les réglages : intensité, gain, bypass, route forcée, Head Tracking, apparence, visualiseur et mode d'énergie. Vos profils personnalisés, empreintes A/B et fichiers WAV ne sont pas supprimés.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) { Text("Réinitialiser les paramètres") }
            }

            // ------------------------------------------------------------ Privacy
            SectionCard(title = "Confidentialité & données", accent = SonicColors.Success) {
                Text(
                    "• Aucune permission INTERNET : l'application ne peut envoyer ni audio ni données.\n" +
                        "• Traitement 100 % local (DSP Kotlin sur l'appareil).\n" +
                        "• Caméra jamais ouverte ; capteurs d'orientation utilisés uniquement si le Head Tracking par capteurs est activé et pendant la lecture.\n" +
                        "• Profils et réglages stockés dans les SharedPreferences privées de l'application.\n" +
                        "• Export uniquement sur votre demande explicite (presse-papiers / partage).\n" +
                        "• Désinstaller l'application supprime profils et réglages.\n" +
                        "• Bypass immédiat et limiteur de sécurité toujours accessibles ; le volume matériel n'est jamais modifié automatiquement.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            Text(
                "Sonic Sphere 0.3.0-alpha01 · Kotlin / Jetpack Compose · DSP local 48 kHz",
                style = MaterialTheme.typography.labelSmall,
                color = SonicColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(6.dp))
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Réinitialiser les paramètres ?") },
            text = { Text("Les réglages reviennent à leurs valeurs par défaut. Vos profils et empreintes A/B sont conservés.") },
            confirmButton = {
                TextButton(onClick = {
                    hub.resetSettings()
                    confirmReset = false
                    notify("Paramètres réinitialisés")
                }) { Text("Réinitialiser") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Annuler") } },
        )
    }
}
