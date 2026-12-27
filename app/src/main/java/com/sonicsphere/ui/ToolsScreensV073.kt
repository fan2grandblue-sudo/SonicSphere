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
import com.sonicsphere.audio.mediaProjectionConsentIntent
import com.sonicsphere.core.audio.CaptureDiagnostics
import com.sonicsphere.core.audio.CaptureVerdict
import com.sonicsphere.core.audio.StepState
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
        if (granted) {
            try {
                captureLauncher.launch(mediaProjectionConsentIntent(mpm))
            } catch (t: Throwable) {
                notify("Capture indisponible sur cet appareil : ${t.message?.take(60) ?: "erreur"}")
            }
        } else notify("Permission micro refusée : la capture externe est impossible.")
    }
    LaunchedEffect(Unit) {
        while (isActive) { tick++; delay(300) }
    }
    // Read telemetry and the nine-step diagnostic on every tick (tick is intentionally read).
    @Suppress("UNUSED_VARIABLE") val currentTick = tick
    val telemetry = hub.captureTelemetry()
    val diag: CaptureDiagnostics = hub.captureDiagnostics()
    val activity = hub.playbackActivity()
    val logLines = hub.captureLog()
    val capturing = state.captureStatus == CaptureStatus.ACTIVE && telemetry.recording
    val sessionOpen = state.captureStatus == CaptureStatus.ACTIVE
    val sinceLastFrameMs = if (telemetry.lastFrameAtMs > 0L) (android.os.SystemClock.elapsedRealtime() - telemetry.lastFrameAtMs).coerceAtLeast(0L) else -1L
    val verdictColor = when (diag.verdict) {
        CaptureVerdict.DSP_ACTIVE -> SonicColors.Success
        CaptureVerdict.ERROR, CaptureVerdict.UNSUPPORTED, CaptureVerdict.INTERRUPTED -> SonicColors.Danger
        CaptureVerdict.NO_OUTPUT, CaptureVerdict.SILENT_PCM -> SonicColors.Danger
        CaptureVerdict.INACTIVE, CaptureVerdict.STARTING -> SonicColors.TextSecondary
        else -> SonicColors.Warning
    }

    fun buildReport(): String {
        val sb = StringBuilder()
        sb.append("Diagnostic capture externe — ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())}\n")
        sb.append("Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) — ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n")
        sb.append("Verdict: ${diag.verdict.name} — ${diag.verdict.label}\n")
        sb.append("Conseil: ${diag.advice}\n")
        for (s in diag.steps) sb.append("${s.step.number}. ${s.step.title} [${s.state.name}] : ${s.detail}\n")
        sb.append("Statut service: ${state.captureStatus.name} (${state.captureMessage.ifBlank { "sans message" }})\n")
        sb.append("Source active: ${state.sourceKind.name}; lecture: ${state.playing}; sortie: ${state.output.label} (${state.output.route})\n")
        sb.append("Format: PCM16 stéréo ${telemetry.sampleRate} Hz demandé; latence capture estimée: ${telemetry.estimatedLatencyMs} ms; tampon sortie: ${state.output.bufferFrames} trames\n")
        sb.append("PCM reçu: ${telemetry.capturedFrames} trames; non silencieuses: ${telemetry.nonSilentFrames}; consommées DSP: ${telemetry.framesConsumed}; dernière trame: ${if (sinceLastFrameMs >= 0L) "il y a $sinceLastFrameMs ms" else "aucune"}\n")
        sb.append("RMS: ${"%.1f".format(telemetry.rmsDb)} dBFS; crête: ${"%.3f".format(telemetry.peak)}; ring: ${telemetry.bufferOccupancyFrames}/${telemetry.bufferCapacityFrames}; underruns: ${telemetry.underrunFrames}; overruns: ${telemetry.overrunFrames}\n")
        sb.append("Erreur de capture: ${telemetry.lastError.ifBlank { "aucune" }}\n")
        sb.append("Lecteurs actifs (anonymes): ${activity.summary()}\n")
        sb.append("CPU: ${"%.1f".format(state.cpuPercent)} %; blocs rendus: ${hub.telemetry.blocks}\n")
        sb.append("Limite: l'identité des applications n'est pas exposée par les API publiques (aucune permission Notification/Usage ajoutée); seuls les usages MEDIA/GAME/UNKNOWN et les apps autorisant la capture sont éligibles.\n")
        sb.append("Journal technique:\n")
        for (line in logLines) sb.append(line).append('\n')
        return sb.toString()
    }

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard(
                title = "Compatibilité audio externe",
                subtitle = "Capture du son d'autres applications — diagnostic réel en 9 étapes, sans simulation",
                accent = SonicColors.Cyan,
            ) {
                InfoBanner(
                    "L'indicateur ACTIF n'est affiché que si le signal PCM capturé est réellement consommé et traité par le moteur DSP. " +
                        "Aucun audio n'est enregistré ni conservé pour le diagnostic. Aucun contournement des protections DRM ou des politiques de capture n'est tenté.",
                    color = SonicColors.Cyan,
                )
                InfoBanner("Verdict : ${diag.verdict.label}\n${diag.advice}", color = verdictColor)
                StatRow("Source audio traitée", state.sourceKind.label, valueColor = if (state.sourceKind == SourceKind.EXTERNAL_CAPTURE) SonicColors.Cyan else SonicColors.TextSecondary)
                StatRow("Session de capture (AudioRecord)", when {
                    telemetry.recording -> "Ouverte — AudioRecord en cours d'enregistrement"
                    sessionOpen -> "Service actif, AudioRecord pas encore enregistrement"
                    else -> "Inactive"
                }, valueColor = if (telemetry.recording) SonicColors.Success else SonicColors.TextSecondary)
            }

            SectionCard(title = "Chaîne de capture — 9 étapes", subtitle = "Chaque étape est vérifiée séparément ; une étape OK ne prouve pas la suivante", accent = SonicColors.Warning) {
                for (s in diag.steps) {
                    Surface(
                        color = SonicColors.Graphite800,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillBadge(when (s.state) {
                                    StepState.OK -> "OK"
                                    StepState.WAITING -> "EN ATTENTE"
                                    StepState.WARNING -> "ATTENTION"
                                    StepState.FAILED -> "ÉCHEC"
                                }, when (s.state) {
                                    StepState.OK -> SonicColors.Success
                                    StepState.WAITING -> SonicColors.TextSecondary
                                    StepState.WARNING -> SonicColors.Warning
                                    StepState.FAILED -> SonicColors.Danger
                                })
                                Text("${s.step.number}. ${s.step.title}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = SonicColors.TextPrimary)
                            }
                            Text(s.detail, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        }
                    }
                }
            }

            SectionCard(title = "Lecteurs actifs & applications sources", subtitle = "Identification d'une session ≠ capture du signal", accent = SonicColors.Violet) {
                StatRow("Activité de lecture détectée par Android", activity.summary(), valueColor = if (activity.started > 0) SonicColors.Blue else SonicColors.TextSecondary)
                Text(
                    "Android expose ces informations de façon anonyme (usage audio, état lecture/pause, politique de capture ; ni UID ni nom d'application). " +
                        "MediaSessionManager peut décrire une session de lecture mais ne capture aucun son ; il n'est pas utilisé ici. " +
                        "Aucune permission Notification Listener ni Usage Access n'est demandée : elles ne sont pas nécessaires pour expliquer la chaîne de capture. " +
                        "Limites connues : les applications qui coupent la capture (allowAudioPlaybackCapture=false, ALLOW_CAPTURE_BY_SYSTEM/NONE), les contenus protégés (DRM), les usages autres que média/jeu/inconnu et les apps ciblant Android 9 ou moins ne fournissent pas de signal capturable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                StatRow("Politique de capture des lecteurs actifs", if (activity.captureBlockedByPolicy > 0) "${activity.captureBlockedByPolicy} lecteur(s) avec capture bloquée" else if (activity.total > 0) "aucun blocage signalé" else "—", valueColor = if (activity.captureBlockedByPolicy > 0) SonicColors.Warning else SonicColors.TextSecondary)
            }

            SectionCard(title = "Contrôles", subtitle = "Le traitement externe est distinct du lecteur interne", accent = SonicColors.Success) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (!recordingGranted) {
                                recordLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                try {
                                    captureLauncher.launch(mediaProjectionConsentIntent(mpm))
                                } catch (t: Throwable) {
                                    notify("Capture indisponible sur cet appareil : ${t.message?.take(60) ?: "erreur"}")
                                }
                            }
                        },
                        enabled = !sessionOpen && state.captureStatus != CaptureStatus.STARTING,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = SonicColors.Success, contentColor = Color(0xFF04140F)),
                    ) { Text("Démarrer la capture") }
                    OutlinedButton(
                        onClick = { hub.stopExternalCapture(); notify("Capture externe arrêtée — lecture arrêtée") },
                        enabled = sessionOpen || state.playing,
                        modifier = Modifier.weight(1f),
                    ) { Text("Arrêter") }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "L'écran de consentement est demandé en mode « écran entier » (MediaProjectionConfig du display par défaut sur Android 14+) : la capture audio de lecture ne fonctionne pas en mode « une seule application ». " +
                        "Sonic Sphere ne demande jamais le focus audio pendant la capture : YouTube ou Musicolet continuent donc de jouer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val report = buildReport()
                        diagnostic = report
                        try {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Sonic Sphere — diagnostic capture", report))
                            notify("Diagnostic copié dans le presse-papiers")
                        } catch (t: Throwable) {
                            notify("Diagnostic généré (copie presse-papiers indisponible)")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Générer et copier le diagnostic") }
                if (diagnostic.isNotBlank()) {
                    Surface(color = SonicColors.Graphite800, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text(diagnostic, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary, modifier = Modifier.padding(10.dp))
                    }
                }
            }

            SectionCard(title = "Télémétrie technique", subtitle = "Compteurs réels — jamais de contenu audio", accent = SonicColors.Cyan) {
                StatRow("Dernier message de capture", state.captureMessage.ifBlank { "—" })
                StatRow("Format demandé", "PCM 16 bits stéréo, ${telemetry.sampleRate} Hz (Android peut rééchantillonner)")
                StatRow("Latence estimée (tampon capture + 30 ms)", if (sessionOpen) "≈ ${telemetry.estimatedLatencyMs} ms" else "—")
                StatRow("Trames PCM reçues / non silencieuses", "${telemetry.capturedFrames} / ${telemetry.nonSilentFrames}", valueColor = if (telemetry.nonSilentFrames > 0) SonicColors.Success else SonicColors.TextSecondary)
                StatRow("Trames consommées par le moteur DSP", telemetry.framesConsumed.toString(), valueColor = if (telemetry.framesConsumed > 0) SonicColors.Success else SonicColors.TextSecondary)
                StatRow("Dernière trame PCM", if (sinceLastFrameMs >= 0L) "il y a $sinceLastFrameMs ms" else "aucune", valueColor = if (sinceLastFrameMs in 0..1500) SonicColors.Success else SonicColors.TextSecondary)
                StatRow("Niveau PCM reçu (RMS / crête)", "${
                    "%.1f".format(telemetry.rmsDb)
                } dBFS / ${"%.3f".format(telemetry.peak)}")
                StatRow("Occupation du ring buffer", "${telemetry.bufferOccupancyFrames} / ${telemetry.bufferCapacityFrames} trames")
                StatRow("Échantillons manquants (underruns)", telemetry.underrunFrames.toString(), valueColor = if (telemetry.underrunFrames > 0) SonicColors.Warning else SonicColors.TextSecondary)
                StatRow("Débordements (overruns, trames anciennes jetées)", telemetry.overrunFrames.toString(), valueColor = if (telemetry.overrunFrames > 0) SonicColors.Warning else SonicColors.TextSecondary)
                StatRow("Dernière erreur de capture", telemetry.lastError.ifBlank { "aucune" }, valueColor = if (telemetry.lastError.isNotBlank()) SonicColors.Warning else SonicColors.TextSecondary)
                StatRow("Permission micro (RECORD_AUDIO)", if (recordingGranted) "Accordée" else "Manquante", valueColor = if (recordingGranted) SonicColors.Success else SonicColors.Warning)
                StatRow("Route de sortie", "${state.output.label} (${state.output.route})")
            }

            SectionCard(title = "Journal technique de capture", subtitle = "Mémoire vive uniquement — effacé à chaque nouvelle session", accent = SonicColors.Blue) {
                if (logLines.isEmpty()) {
                    EmptyHint("Aucune session de capture depuis le démarrage de l'application.")
                } else {
                    Text(
                        logLines.takeLast(40).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextPrimary,
                    )
                }
                StatRow("Lignes conservées", logLines.size.toString())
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
