package com.sonicsphere.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sonicsphere.audio.CaptureStatus
import com.sonicsphere.core.audio.CaptureDiagnostics
import com.sonicsphere.core.audio.CaptureVerdict
import com.sonicsphere.core.audio.StepState
import com.sonicsphere.service.DiagnosticsInfo
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState

@Composable
fun DiagnosticsScreen(hub: EngineHub, state: HubState) {
    var info by remember { mutableStateOf(hub.diagnostics()) }
    var captureDiag by remember { mutableStateOf(hub.captureDiagnostics()) }
    var captureLog by remember { mutableStateOf(hub.captureLog()) }
    var playbackText by remember { mutableStateOf(hub.playbackActivity().summary()) }
    // The hub publishes state at 20 Hz (5 Hz in energy saving mode): recompute on each publication.
    LaunchedEffect(state) {
        info = hub.diagnostics()
        captureDiag = hub.captureDiagnostics()
        captureLog = hub.captureLog()
        playbackText = hub.playbackActivity().summary()
    }

    GradientBackground(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "actions") {
                SectionCard(title = "Diagnostic", subtitle = "Capacités disponibles, état du flux, mesures", accent = SonicColors.Cyan) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = { info = hub.diagnostics() }, modifier = Modifier.weight(1f)) { Text("Rafraîchir") }
                        OutlinedButton(onClick = { hub.toggleBypass() }, modifier = Modifier.weight(1f)) { Text("Tester bypass A/B") }
                    }
                    InfoBanner(
                        "La latence affichée est une estimation (latence AudioTrack + taille du tampon), pas une mesure bout en bout. Les chiffres CPU proviennent du temps de rendu réel par bloc de 256 échantillons.",
                        color = SonicColors.TextSecondary,
                    )
                }
            }
            item(key = "engine") {
                SectionCard(title = "Moteur & appareil", accent = SonicColors.Blue) {
                    StatRow("Appareil", info.device)
                    StatRow("Android SDK", info.androidSdk.toString())
                    StatRow("Fréquence d'échantillonnage", "${info.sampleRate} Hz")
                    StatRow("Taille de bloc", "${info.blockFrames} échantillons (${"%.1f".format(info.blockFrames * 1000f / info.sampleRate)} ms)")
                    StatRow("Format AudioTrack", info.audioTrackFormat)
                    StatRow("Service démarré", if (info.serviceRunning) "Oui" else "Non")
                    StatRow("Lecture en cours", if (info.playing) "Oui" else "Non", valueColor = if (info.playing) SonicColors.Success else SonicColors.TextSecondary)
                    StatRow("Blocs rendus", info.blocksRendered.toString())
                    StatRow("CPU (temps de rendu)", "%.1f %%".format(info.cpuPercent), valueColor = if (info.cpuPercent > 80f) SonicColors.Danger else SonicColors.TextPrimary)
                    StatRow("Temps moyen par bloc", "%.3f ms".format(info.avgBlockMs))
                    StatRow("Source sonore", state.sourceKind.label)
                }
            }
            item(key = "output") {
                SectionCard(title = "Sortie audio", accent = SonicColors.Violet) {
                    StatRow("Route active", info.outputRoute.label)
                    StatRow("Périphérique", info.outputLabel)
                    StatRow("Route détectée", state.output.detectedLabel)
                    StatRow("Latence estimée", "%.1f ms".format(info.estimatedLatencyMs))
                    StatRow("Basse latence demandée", if (info.lowLatencyRequested) "Oui" else "Non")
                    StatRow("Basse latence accordée", when {
                        !info.playing -> "À vérifier en lecture"
                        info.lowLatencyGranted -> "Oui"
                        else -> "Non"
                    })
                    StatRow("Tampon AudioTrack", if (state.output.bufferFrames > 0) "${state.output.bufferFrames} trames" else "—")
                }
            }
            item(key = "effects") {
                SectionCard(title = "Traitement en cours", accent = SonicColors.Cyan) {
                    StatRow("Mode", state.activeModeName)
                    StatRow("Automatisation", state.automation)
                    StatRow("Bypass", if (state.bypass) "Oui" else "Non", valueColor = if (state.bypass) SonicColors.Warning else SonicColors.TextPrimary)
                    StatRow("Couches actives", info.activeEffects.size.toString())
                    if (info.activeEffects.isEmpty()) {
                        EmptyHint("Aucun effet actif (bypass ou couches désactivées).")
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (t in info.activeEffects) {
                                PillBadge(t.label, sourceColor(t))
                            }
                        }
                    }
                }
            }
            item(key = "capture") {
                SectionCard(title = "Capture externe (bêta)", accent = SonicColors.Warning) {
                    StatRow("Statut", info.captureStatus.label, valueColor = captureColor(info.captureStatus))
                    if (info.captureMessage.isNotBlank()) {
                        Text(info.captureMessage, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    }
                    StatRow("Verdict réel", captureDiag.verdict.label, valueColor = diagnosticsVerdictColor(captureDiag.verdict))
                    Text(captureDiag.advice, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    Text("Chaîne de capture — 9 étapes vérifiées séparément", style = MaterialTheme.typography.labelSmall, color = SonicColors.Warning)
                    for (s in captureDiag.steps) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillBadge(stepLabel(s.state), stepColor(s.state))
                            Text("${s.step.number}. ${s.step.title}", style = MaterialTheme.typography.labelMedium)
                        }
                        Text(s.detail, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    }
                    StatRow("Lecteurs actifs (données anonymes Android)", playbackText)
                    if (captureLog.isNotEmpty()) {
                        Text("Journal technique (${captureLog.size} lignes, jamais persisté, sans contenu audio)", style = MaterialTheme.typography.labelSmall, color = SonicColors.Cyan)
                        Text(captureLog.takeLast(14).joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    }
                    Text(
                        "Niveau 1 : flux interne Sonic Sphere (démo, sinus, WAV) — fonctionne sans permission spéciale.\n" +
                            "Niveau 2 : capture d'autres applications compatibles via AudioPlaybackCapture — consentement à chaque session, l'application source peut refuser, le son original continue (écho possible).\n" +
                            "Niveau 3 : traitement système global — NON disponible : Android ne fournit pas d'API publique pour réinjecter le son de toutes les applications.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                }
            }
            item(key = "conflicts") {
                SectionCard(title = "Conflits & garde-fous", accent = SonicColors.Warning) {
                    if (info.conflicts.isEmpty()) {
                        InfoBanner("Aucun conflit détecté dans la configuration actuelle.", color = SonicColors.Success)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (c in info.conflicts) ConflictRow(c)
                        }
                    }
                    StatRow("Plafond du limiteur", "toujours actif (≤ 98 %)")
                    StatRow("Permission INTERNET", "non demandée")
                }
            }
            item(key = "privacy") {
                SectionCard(title = "Confidentialité", accent = SonicColors.Success) {
                    Text(
                        "Aucune donnée audio ni aucun profil ne quitte l'appareil : l'application ne déclare pas la permission INTERNET. Les profils sont stockés dans les SharedPreferences privées de l'application ; l'export JSON n'a lieu que sur action explicite.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                }
            }
        }
    }
}

private fun stepLabel(state: StepState): String = when (state) {
    StepState.OK -> "OK"
    StepState.WAITING -> "EN ATTENTE"
    StepState.WARNING -> "ATTENTION"
    StepState.FAILED -> "ÉCHEC"
}

private fun stepColor(state: StepState) = when (state) {
    StepState.OK -> SonicColors.Success
    StepState.WAITING -> SonicColors.TextSecondary
    StepState.WARNING -> SonicColors.Warning
    StepState.FAILED -> SonicColors.Danger
}

private fun diagnosticsVerdictColor(v: CaptureVerdict) = when (v) {
    CaptureVerdict.DSP_ACTIVE -> SonicColors.Success
    CaptureVerdict.ERROR, CaptureVerdict.UNSUPPORTED, CaptureVerdict.INTERRUPTED -> SonicColors.Danger
    CaptureVerdict.NO_OUTPUT, CaptureVerdict.SILENT_PCM, CaptureVerdict.PCM_NOT_PROCESSED, CaptureVerdict.WAITING_FOR_PCM ->
        if (v == CaptureVerdict.NO_OUTPUT || v == CaptureVerdict.SILENT_PCM) SonicColors.Danger else SonicColors.Warning
    else -> SonicColors.TextSecondary
}

private fun captureColor(status: CaptureStatus) = when (status) {
    CaptureStatus.ACTIVE -> SonicColors.Success
    CaptureStatus.NEEDS_PERMISSION, CaptureStatus.STARTING -> SonicColors.Warning
    CaptureStatus.ERROR, CaptureStatus.UNSUPPORTED -> SonicColors.Danger
    else -> SonicColors.TextSecondary
}
