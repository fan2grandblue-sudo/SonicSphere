package com.sonicsphere.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sonicsphere.audio.CaptureStatus
import com.sonicsphere.audio.describeAvailability
import com.sonicsphere.core.audio.CaptureReliability
import com.sonicsphere.core.audio.CaptureStage
import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import com.sonicsphere.service.SourceKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * v0.7.3 — Dedicated "External audio compatibility" screen.
 * The DSP state is shown as active ONLY when external capture is really active and selected.
 * Source app identity is never invented: Android's public APIs do not expose it.
 */
@Composable
fun ExternalAudioScreen(hub: EngineHub, state: HubState, notify: (String) -> Unit) {
    val context = LocalContext.current
    val mpm = remember { context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager }
    var diagnostic by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    val recordingGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val captureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
            hub.requestExternalCapture(result.resultCode, data)
            notify("Consentement accordé : démarrage de la capture…")
        } else {
            notify("Consentement refusé : aucun flux externe ne sera traité.")
        }
    }
    val recordLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) captureLauncher.launch(mpm.createScreenCaptureIntent())
        else notify("Permission micro refusée : la capture externe est impossible.")
    }
    LaunchedEffect(Unit) {
        while (isActive) { tick++; delay(300) }
    }
    // Read telemetry on every tick (tick is intentionally read to trigger recomposition).
    @Suppress("UNUSED_VARIABLE") val currentTick = tick
    val telemetry = hub.captureTelemetry()
    val stage = hub.captureStage()
    val capturing = state.captureStatus == CaptureStatus.ACTIVE
    val dspActive = CaptureReliability.isDspReallyActive(stage)
    val dspLabel = when {
        dspActive -> "Actif — le flux capturé est réellement consommé par le moteur DSP"
        stage == CaptureStage.SESSION_STARTED -> "En attente — session ouverte, aucun PCM reçu"
        stage == CaptureStage.PCM_RECEIVING -> "En attente — PCM reçu, moteur DSP pas encore alimenté"
        stage == CaptureStage.PCM_SILENT -> "En attente — flux silencieux reçu, moteur DSP pas encore alimenté"
        stage == CaptureStage.NO_AUDIO -> "Inactif — aucun flux PCM reçu"
        else -> "Inactif — aucun flux externe traité"
    }
    val dspColor = if (dspActive) SonicColors.Success else SonicColors.TextSecondary
    val sourceLabel = if (capturing) "Session externe ouverte (application non identifiable via l'API publique)" else "Aucune source externe active"
    val sinceLastFrameMs = if (telemetry.lastFrameAtMs > 0L) (android.os.SystemClock.elapsedRealtime() - telemetry.lastFrameAtMs).coerceAtLeast(0L) else -1L

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard(
                title = "Compatibilité audio externe",
                subtitle = "Capture du son d'autres applications — état réel, sans simulation",
                accent = SonicColors.Cyan,
            ) {
                InfoBanner(
                    "Sonic Sphere ne peut traiter que les applications qui autorisent la capture (Android 10+, consentement MediaProjection, RECORD_AUDIO). " +
                        "Le son original continue d'être joué par l'application source : la copie traitée s'ajoute, avec un risque d'écho et une latence variable. " +
                        "Aucun contournement des protections n'est tenté.",
                    color = SonicColors.Cyan,
                )
                StatRow("État réel du pipeline", CaptureReliability.label(stage), valueColor = when (stage) {
                    CaptureStage.DSP_PROCESSING -> SonicColors.Success
                    CaptureStage.NO_AUDIO, CaptureStage.ERROR, CaptureStage.UNSUPPORTED -> SonicColors.Warning
                    else -> SonicColors.TextSecondary
                })
                StatRow("Application source détectée", sourceLabel, valueColor = SonicColors.TextSecondary)
                StatRow("Session de capture", if (capturing) "Session ouverte (AudioRecord démarré)" else "Capture inactive", valueColor = if (capturing) SonicColors.Success else SonicColors.TextSecondary)
                StatRow("État du traitement DSP", dspLabel, valueColor = dspColor)
                StatRow("Source audio traitée", state.sourceKind.label, valueColor = SonicColors.Cyan)
                StatRow("Format audio (imposé par Android)", "PCM 16 bits stéréo (48 kHz demandé)", valueColor = SonicColors.TextSecondary)
                StatRow("Fréquence d'échantillonnage", "${telemetry.sampleRate} Hz")
                StatRow("Canaux", "${telemetry.channels} (stéréo)")
                StatRow("Latence estimée (tampon capture + 30 ms)", if (capturing) "≈ ${telemetry.estimatedLatencyMs} ms" else "—")
                StatRow("Permission micro (RECORD_AUDIO)", if (recordingGranted) "Accordée" else "Manquante", valueColor = if (recordingGranted) SonicColors.Success else SonicColors.Warning)
                StatRow("Consentement MediaProjection", if (capturing) "Accordé pour cette session" else "Non actif", valueColor = if (capturing) SonicColors.Success else SonicColors.TextSecondary)
                StatRow("Trames PCM reçues", if (capturing) "${telemetry.capturedFrames}" else "0")
                StatRow("Trames consommées par le DSP", if (capturing) "${telemetry.framesConsumed}" else "0", valueColor = if (dspActive) SonicColors.Success else SonicColors.TextSecondary)
                StatRow("Dernière trame PCM", if (sinceLastFrameMs >= 0L) "il y a $sinceLastFrameMs ms" else "aucune", valueColor = if (sinceLastFrameMs in 0..1500) SonicColors.Success else SonicColors.Warning)
                StatRow("Niveau PCM reçu (RMS / crête)", if (capturing) "${"%.1f".format(telemetry.rmsDb)} dBFS / ${"%.3f".format(telemetry.peak)}" else "—")
                StatRow("Occupation du ring buffer", if (capturing) "${telemetry.bufferOccupancyFrames} / ${telemetry.bufferCapacityFrames} trames" else "—")
                StatRow("Échantillons manquants (underruns)", if (capturing) "${telemetry.underrunFrames}" else "0", valueColor = if (telemetry.underrunFrames > 0) SonicColors.Warning else SonicColors.TextSecondary)
                StatRow("Débordements (overruns, trames anciennes jetées)", if (capturing) "${telemetry.overrunFrames}" else "0", valueColor = if (telemetry.overrunFrames > 0) SonicColors.Warning else SonicColors.TextSecondary)
                if (state.captureMessage.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(state.captureMessage, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                }
                if (!capturing) {
                    InfoBanner(
                        "Motif : " + when {
                            !recordingGranted -> "permission micro manquante."
                            state.captureStatus == CaptureStatus.UNSUPPORTED -> "AudioPlaybackCapture non prise en charge sur cet appareil ou cette version d'Android."
                            state.captureStatus == CaptureStatus.ERROR -> state.captureMessage.ifBlank { "erreur de capture (voir ci-dessus)." }
                            state.captureStatus == CaptureStatus.STOPPED -> "capture arrêtée ou interrompue par Android."
                            state.sourceKind != SourceKind.EXTERNAL_CAPTURE -> "capture non démarrée ; le lecteur interne ou la démo est la source active."
                            else -> "en attente du consentement utilisateur."
                        },
                        color = SonicColors.Warning,
                    )
                }
            }

            SectionCard(title = "Contrôles", subtitle = "Le traitement externe est distinct du lecteur interne", accent = SonicColors.Success) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (!recordingGranted) recordLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            else captureLauncher.launch(mpm.createScreenCaptureIntent())
                        },
                        enabled = !capturing,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = SonicColors.Success, contentColor = Color(0xFF04140F)),
                    ) { Text("Démarrer la capture") }
                    OutlinedButton(
                        onClick = { hub.stopExternalCapture(); notify("Capture externe arrêtée") },
                        enabled = capturing,
                        modifier = Modifier.weight(1f),
                    ) { Text("Arrêter") }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val sb = StringBuilder()
                        sb.append("Diagnostic capture externe — ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())}\n")
                        sb.append("Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) — ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n")
                        sb.append("Statut: ${state.captureStatus.name} (${state.captureMessage.ifBlank { "sans message" }})\n")
                        sb.append("Étape réelle du pipeline: ${stage.name} — ${CaptureReliability.label(stage)}\n")
                        sb.append("Source active: ${state.sourceKind.name}; DSP externe réellement alimenté: $dspActive\n")
                        sb.append("Format: PCM16 stéréo ${telemetry.sampleRate} Hz; latence estimée: ${telemetry.estimatedLatencyMs} ms; tampon: ${state.output.bufferFrames} trames; sortie: ${state.output.estimatedLatencyMs} ms\n")
                        sb.append("PCM reçu: ${telemetry.capturedFrames} trames; consommées DSP: ${telemetry.framesConsumed}; dernière trame: ${if (sinceLastFrameMs >= 0L) "il y a $sinceLastFrameMs ms" else "aucune"}\n")
                        sb.append("RMS: ${"%.1f".format(telemetry.rmsDb)} dBFS; crête: ${"%.3f".format(telemetry.peak)}; ring: ${telemetry.bufferOccupancyFrames}/${telemetry.bufferCapacityFrames}\n")
                        sb.append("Underruns: ${telemetry.underrunFrames}; overruns: ${telemetry.overrunFrames}\n")
                        sb.append("Sortie: ${state.output.label}; route: ${state.output.route}; CPU: ${"%.1f".format(state.cpuPercent)} %\n")
                        sb.append("Permission micro: ${if (recordingGranted) "accordée" else "manquante"}; consentement: ${if (capturing) "actif" else "inactif"}\n")
                        sb.append("Limite: l'application source n'est pas identifiable par les API publiques; seules les usages MEDIA/GAME/UNKNOWN et les apps autorisant la capture sont éligibles.\n")
                        diagnostic = sb.toString()
                        notify("Diagnostic généré")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Lancer le diagnostic") }
                if (diagnostic.isNotBlank()) {
                    Surface(color = SonicColors.Graphite800, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text(diagnostic, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary, modifier = Modifier.padding(10.dp))
                    }
                }
            }

            SectionCard(title = "Notes Android", subtitle = "Ce que la plateforme permet réellement", accent = SonicColors.Violet) {
                Text(describeAvailability(context), style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
            }
        }
    }
}

/**
 * v0.7.3 — Real-time musical analyzer. Every value comes from the engine/analyzer;
 * absent measurements show "Analyse insuffisante" instead of synthetic values.
 */
@Composable
fun AnalyzerScreen(hub: EngineHub, state: HubState, notify: (String) -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val spectrum = remember { FloatArray(48) }
    LaunchedEffect(Unit) {
        while (isActive) { tick++; delay(200) }
    }
    @Suppress("UNUSED_VARIABLE") val currentTick = tick
    val m = hub.smart.analyzer.current()
    val decision = state.smartDecision
    hub.copySpectrum(spectrum)
    val peakDb = DspMath.gainToDb(state.levels.peak.coerceAtLeast(1e-6f))
    val rmsDb = DspMath.gainToDb(state.levels.rms.coerceAtLeast(1e-6f))
    // The loudness normalizer's true-peak estimate is published as measuredPeakDb; use it when available.
    val valid = m.valid
    fun f(v: Float, digits: Int = 1) = "%.${digits}f".format(v)

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard(title = "Analyseur musical", subtitle = "Mesures réelles du flux traité (mise à jour 5 Hz)", accent = SonicColors.Cyan) {
                if (!valid) {
                    InfoBanner("Analyse insuffisante : aucun signal analysable pour l'instant. Lancez une lecture ou activez SMART pour alimenter l'analyseur.", color = SonicColors.Warning)
                }
                StatRow("Source audio active", state.sourceKind.label, valueColor = SonicColors.Cyan)
                StatRow("BPM estimé", if (valid && m.tempoBpm > 0f) "${f(m.tempoBpm, 0)} BPM" else "Analyse insuffisante")
                StatRow("Confiance BPM", if (valid) "${f(m.tempoConfidence * 100f, 0)} %" else "—")
                StatRow("Niveau RMS (analyse)", if (valid) "${f(m.rmsDb)} dBFS" else "—")
                StatRow("Niveau RMS (sortie)", "${f(rmsDb)} dBFS")
                StatRow("Crête échantillon (sortie)", "${f(peakDb)} dBFS (${f(state.levels.peak, 3)})")
                StatRow("True peak estimé (normaliseur)", if (state.normEnabled) "protection active" else "normalisation OFF", valueColor = SonicColors.TextSecondary)
                StatRow("Énergie / dynamique", if (valid) "${f(m.rmsDb)} dB · écart ${f(m.dynamicSpreadDb)} dB" else "—")
                StatRow("Densité spectrale (graves/médiums/aigus)", if (valid) "${f(m.lowRatio * 100f, 0)} / ${f(m.midRatio * 100f, 0)} / ${f(m.highRatio * 100f, 0)} %" else "—")
                StatRow("Détection vocale (indicative, stabilité)", if (valid) "${f(m.voiceScore * 100f, 0)} % / ${f((decision?.voiceConfidence ?: 0f) * 100f, 0)} %" else "—")
                StatRow("Voice Anchor", if (decision?.voiceAnchor == true) "Actif — mouvement spatial restreint" else "Inactif", valueColor = if (decision?.voiceAnchor == true) SonicColors.Success else SonicColors.TextSecondary)
                StatRow("Dynamic Environment", decision?.dynamicEnvironment ?: "Analyse insuffisante")
                StatRow("Environnement — profondeur / largeur / diffusion", if (decision != null) "${"%.0f".format(decision.environmentDepth * 100f)} % / ${"%.0f".format(decision.environmentWidth * 100f)} % / ${"%.0f".format(decision.environmentDiffusion * 100f)} %" else "—")
                StatRow("Prochaine évolution possible", decision?.pendingProfile?.let { com.sonicsphere.core.modes.Modes.spec(it).name } ?: "Aucune")
                StatRow("Mode spatial", state.activeModeName, valueColor = SonicColors.Blue)
                StatRow("Intensité", "${f(state.masterIntensity * 100f, 0)} %")
                StatRow("Preset / profil actif", state.activeProfileName ?: state.activeModeName)
                StatRow("SMART", if (state.automation == "SMART") "Actif" else "Inactif", valueColor = if (state.automation == "SMART") SonicColors.Success else SonicColors.TextSecondary)
                StatRow("Normalisation", if (state.normEnabled) "${state.normMode} · cible ${f(state.normTargetLufs)} LUFS" else "OFF")
                StatRow("Limiteur (réduction de gain)", "${f(state.levels.limiterGrDb)} dB")
                StatRow("Bypass (comparaison A/B)", if (state.bypass) "Actif — signal original" else "Inactif — signal traité", valueColor = if (state.bypass) SonicColors.Warning else SonicColors.Success)
                Spacer(Modifier.height(6.dp))
                Text("Spectre (48 bandes, 0–1)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = SonicColors.TextSecondary)
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    for (i in 0 until 24) {
                        val v = spectrum.getOrElse(i * 2) { 0f }.coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier.weight(1f).fillMaxSize().padding(top = (60 * (1f - v)).dp),
                        ) {
                            Surface(color = SonicColors.Cyan, shape = RoundedCornerShape(2.dp), modifier = Modifier.fillMaxSize()) {}
                        }
                    }
                }
            }
            SectionCard(title = "Dernière décision SMART", subtitle = decision?.let { "Confiance ${f(it.confidence * 100f, 0)} %" } ?: "SMART inactif", accent = SonicColors.Success) {
                if (decision == null) {
                    Text("Aucune décision : activez SMART depuis l'écran SMART ou l'interface principale.", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                } else {
                    StatRow("Profil actif", com.sonicsphere.core.modes.Modes.spec(decision.profile).name, valueColor = SonicColors.Success)
                    StatRow("Profil précédent", decision.previousProfile?.let { com.sonicsphere.core.modes.Modes.spec(it).name } ?: "—")
                    StatRow("Motif du dernier changement", decision.lastChangeReason.ifBlank { "Aucun changement accepté" })
                    StatRow("Contenu estimé", decision.content.label)
                    StatRow("Raison courante", decision.reason)
                    StatRow("Intensité SMART", "${f(decision.intensity * 100f, 0)} %")
                }
            }
        }
    }
}
