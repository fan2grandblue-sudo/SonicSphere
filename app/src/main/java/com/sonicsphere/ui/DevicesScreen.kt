package com.sonicsphere.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sonicsphere.audio.CaptureStatus
import com.sonicsphere.audio.describeAvailability
import com.sonicsphere.audio.mediaProjectionConsentIntent
import com.sonicsphere.core.engine.OutputRoute
import com.sonicsphere.core.spatial.HeadTracking
import com.sonicsphere.core.spatial.HeadTrackingMethod
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import com.sonicsphere.service.SourceKind
import kotlin.math.roundToInt

/**
 * Devices screen: Head Tracking (with honest compatibility state), floating
 * overlay, audio source, output route and external capture.
 */
@Composable
fun DevicesScreen(hub: EngineHub, state: HubState, notify: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasNotif by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= 33) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true,
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlay = Settings.canDrawOverlays(context)
                if (Build.VERSION.SDK_INT >= 33) {
                    hasNotif = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotif = granted
        notify(if (granted) "Notifications autorisées" else "Notifications refusées : le service reste actif, sans notification visible")
    }
    val openWavLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            notify("Chargement du fichier WAV…")
            hub.loadWavFromUri(uri) { _, msg -> notify(msg) }
        }
    }
    val mpm = remember { context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager }
    val captureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            hub.requestExternalCapture(result.resultCode, data)
            notify("Consentement accordé : démarrage de la capture…")
        } else {
            notify("Capture annulée : consentement refusé.")
        }
    }
    fun startConsentFlow() {
        try {
            captureLauncher.launch(mediaProjectionConsentIntent(mpm))
        } catch (t: Throwable) {
            notify("Capture indisponible sur cet appareil : ${t.message?.take(60) ?: "erreur"}")
        }
    }
    val recordLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startConsentFlow() else notify("Permission micro refusée : la capture externe est impossible.")
    }

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ------------------------------------------------------------ Head Tracking
            SectionCard(
                title = "Head Tracking",
                subtitle = "Orientation de la scène sonore — état réel de compatibilité",
                accent = SonicColors.Cyan,
            ) {
                ToggleRow(
                    title = "Activer le Head Tracking",
                    subtitle = when {
                        !state.headEnabled -> "Désactivé : la scène suit uniquement le mode spatial sélectionné."
                        state.headEffectiveMethod == HeadTrackingMethod.PHONE_SENSOR -> "Actif avec les capteurs du téléphone (approximation de l'orientation). Capteur actif seulement pendant la lecture."
                        else -> "Actif en spatialisation simulée : le mode (4D/8D/16D) anime la scène, aucun capteur n'est utilisé."
                    },
                    checked = state.headEnabled,
                    onCheckedChange = { hub.setHeadTrackingEnabled(it) },
                )

                Text("Méthodes", style = MaterialTheme.typography.titleSmall, color = SonicColors.TextPrimary)
                val statuses = HeadTracking.methods(state.headSensorDetail)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (status in statuses) {
                        val selected = state.headMethod == status.method
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) SonicColors.Cyan.copy(alpha = 0.12f) else SonicColors.Graphite700.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, if (selected) SonicColors.Cyan.copy(alpha = 0.75f) else SonicColors.Outline),
                            modifier = Modifier.fillMaxWidth().clickable(enabled = status.available) { hub.setHeadMethod(status.method) },
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        status.method.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (status.available) (if (selected) SonicColors.Cyan else SonicColors.TextPrimary) else SonicColors.TextSecondary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (selected) {
                                        PillBadge("Choisie", SonicColors.Cyan)
                                    } else if (!status.available) {
                                        PillBadge("Indisponible", SonicColors.TextSecondary)
                                    }
                                }
                                Text(status.method.summary, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                                Text(
                                    status.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (status.available) SonicColors.Success else SonicColors.Warning,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                StatRow(
                    "Capteur d'orientation",
                    if (state.headSensorAvailable) "Détecté" else "Absent",
                    valueColor = if (state.headSensorAvailable) SonicColors.Success else SonicColors.Warning,
                )
                state.headSensorDetail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary) }
                StatRow("Méthode réellement appliquée", state.headEffectiveMethod.label, valueColor = SonicColors.Cyan)
                if (state.headEnabled && state.headEffectiveMethod == HeadTrackingMethod.PHONE_SENSOR) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatPill("Lacet (yaw)", "%+.1f°".format(state.headYawDeg), Modifier.weight(1f), SonicColors.Cyan)
                        StatPill("Tangage (pitch)", "%+.1f°".format(state.headPitchDeg), Modifier.weight(1f), SonicColors.Cyan)
                    }
                }

                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Sensibilité", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    Text("%.2f×".format(state.headSensitivity), style = MaterialTheme.typography.labelMedium, color = SonicColors.Cyan)
                }
                Slider(
                    value = state.headSensitivity.coerceIn(0.3f, 2.5f),
                    onValueChange = { hub.setHeadSensitivity(it) },
                    valueRange = 0.3f..2.5f,
                    enabled = state.headEnabled,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = { hub.recenterHead() },
                    enabled = state.headEnabled,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Recentrer la scène sonore") }

                when {
                    state.headEnabled && state.headEffectiveMethod == HeadTrackingMethod.PHONE_SENSOR -> InfoBanner(
                        "Approximation honnête : le vecteur de rotation mesure l'orientation du téléphone, pas celle de votre tête. Tenez le téléphone devant vous, écran vers votre visage ; tournez le corps ou l'appareil pour faire glisser la scène. Lissage ≈ 90 ms, zone morte 0,6°, azimut borné (±75°). Traitement 100 % local, caméra jamais ouverte, aucune donnée transmise.",
                        color = SonicColors.Warning,
                    )
                    state.headEnabled -> InfoBanner(
                        "Spatialisation simulée : la scène est animée par le mode spatial (4D, 8D, 16D). Aucun capteur n'est lu. Choisissez « Capteurs du téléphone » si un capteur d'orientation est détecté.",
                        color = SonicColors.Cyan,
                    )
                    else -> InfoBanner(
                        "Le suivi de tête natif (casque compatible) et l'estimation de pose par caméra frontale ne sont pas implémentés dans cette version : ils sont listés comme indisponibles pour rester transparent. Le téléphone n'expose pas de capteur de tête.",
                        color = SonicColors.TextSecondary,
                    )
                }
            }

            // ------------------------------------------------------------ Overlay
            SectionCard(title = "Overlay flottant", subtitle = "Contrôles au-dessus des autres applications (distinct du widget)", accent = SonicColors.Violet) {
                ToggleRow(
                    title = "Afficher l'overlay",
                    subtitle = if (hasOverlay) "Permission accordée. Bulle compacte déplaçable + panneau étendu, position mémorisée."
                    else "Permission « Afficher par-dessus les autres applications » non accordée.",
                    checked = state.overlayEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !Settings.canDrawOverlays(context)) {
                            notify("Autorisez d'abord « Afficher par-dessus les autres applications ».")
                            try {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                                )
                            } catch (_: Throwable) {
                                notify("Réglages d'overlay introuvables sur cet appareil.")
                            }
                        } else {
                            hub.setOverlayEnabled(enabled)
                            notify(if (enabled) "Overlay activé (bulle flottante)" else "Overlay désactivé")
                        }
                    },
                )
                if (!hasOverlay) {
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                            } catch (_: Throwable) {
                                notify("Réglages d'overlay introuvables sur cet appareil.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Ouvrir les réglages « Afficher par-dessus »") }
                }
                if (Build.VERSION.SDK_INT >= 33 && !hasNotif) {
                    OutlinedButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Autoriser les notifications du service")
                    }
                }
                InfoBanner(
                    "L'overlay n'affiche jamais un traitement actif si aucun flux n'est traité : en pause, il indique « En pause — aucun flux traité ». Sur les écrans sensibles (banque, paiement), Android ou l'application peuvent le masquer. Si Android refuse un démarrage depuis l'arrière-plan, ouvrez l'application.",
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ Output & latency
            SectionCard(title = "Sortie audio", subtitle = "Route détectée, adaptation manuelle, latence", accent = SonicColors.Blue) {
                StatRow("Sortie détectée", state.output.detectedLabel)
                StatRow("Sortie utilisée", state.output.label, valueColor = SonicColors.Blue)
                val routeOptions = remember { listOf("Auto") + OutputRoute.entries.map { it.label } }
                val overrideRoute = state.output.override
                val routeIndex = if (overrideRoute == null) 0 else 1 + OutputRoute.entries.indexOf(overrideRoute)
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Route utilisée pour les réglages", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    Text(state.output.route.label, style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                }
                ChipRow(
                    options = routeOptions,
                    selectedIndex = routeIndex.coerceAtLeast(0),
                    onSelect = { index ->
                        hub.setOutputOverride(if (index == 0) null else OutputRoute.entries[index - 1])
                    },
                )
                Text(
                    "« Auto » suit le périphérique réellement détecté par Android. Android ne révèle pas le modèle exact d'un casque : seul le type de sortie est connu. Le mode Headphone Adapt et les réglages associés utilisent cette route.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                StatRow("Latence estimée", "%.0f ms".format(state.output.estimatedLatencyMs))
            }

            // ------------------------------------------------------------ Source
            SectionCard(title = "Source sonore", subtitle = "Ce que le moteur traite réellement", accent = SonicColors.Success) {
                val options = SourceKind.entries.map { it.label }
                ChipRow(
                    options = options,
                    selectedIndex = SourceKind.entries.indexOf(state.sourceKind),
                    onSelect = { index ->
                        val kind = SourceKind.entries[index]
                        when (kind) {
                            SourceKind.EXTERNAL_CAPTURE -> notify("Utilisez le bouton « Démarrer la capture » dans la section Capture externe.")
                            SourceKind.WAV_FILE -> if (state.wavName.isBlank()) openWavLauncher.launch(arrayOf("audio/*")) else hub.setSource(kind)
                            else -> hub.setSource(kind)
                        }
                    },
                    accent = SonicColors.Success,
                )
                Text(state.sourceKind.description, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                if (state.sourceKind == SourceKind.TEST_TONE) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Fréquence du sinus de test", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        Text("${state.testToneHz.roundToInt()} Hz", style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                    }
                    Slider(
                        value = state.testToneHz.coerceIn(40f, 4000f),
                        onValueChange = { hub.setTestToneHz(it) },
                        valueRange = 40f..4000f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                StatRow("Fichier WAV chargé", state.wavName.ifBlank { "Aucun" })
                OutlinedButton(
                    onClick = { openWavLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Choisir un fichier WAV (PCM ou flottant)") }
                Text(
                    "Le fichier est lu en boucle par le moteur (rééchantillonné à 48 kHz si besoin) et reste sur l'appareil.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ External capture
            SectionCard(title = "Capture externe d'autres applications", subtitle = "Bêta — AudioPlaybackCapture (Android 10+)", accent = SonicColors.Warning) {
                InfoBanner(describeAvailability(context), color = SonicColors.Warning)
                StatRow(
                    "Statut de la capture",
                    state.captureStatus.label,
                    valueColor = when (state.captureStatus) {
                        CaptureStatus.ACTIVE -> SonicColors.Success
                        CaptureStatus.STARTING, CaptureStatus.NEEDS_PERMISSION -> SonicColors.Warning
                        CaptureStatus.ERROR, CaptureStatus.UNSUPPORTED -> SonicColors.Danger
                        else -> SonicColors.TextSecondary
                    },
                )
                if (state.captureMessage.isNotBlank()) {
                    Text(state.captureMessage, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                }
                val captureDiag = hub.captureDiagnostics()
                StatRow(
                    "Verdict réel (9 étapes)",
                    captureDiag.verdict.label,
                    valueColor = when (captureDiag.verdict) {
                        com.sonicsphere.core.audio.CaptureVerdict.DSP_ACTIVE -> SonicColors.Success
                        com.sonicsphere.core.audio.CaptureVerdict.ERROR, com.sonicsphere.core.audio.CaptureVerdict.UNSUPPORTED -> SonicColors.Danger
                        com.sonicsphere.core.audio.CaptureVerdict.INACTIVE, com.sonicsphere.core.audio.CaptureVerdict.STARTING -> SonicColors.TextSecondary
                        else -> SonicColors.Warning
                    },
                )
                Text(captureDiag.advice, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                val capturing = state.captureStatus == CaptureStatus.ACTIVE
                Button(
                    onClick = {
                        if (capturing) {
                            hub.stopExternalCapture()
                            notify("Capture externe arrêtée")
                        } else {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                startConsentFlow()
                            } else {
                                recordLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (capturing) SonicColors.Danger else SonicColors.Warning,
                        contentColor = if (capturing) Color.White else Color(0xFF1A1203),
                    ),
                ) { Text(if (capturing) "Arrêter la capture" else "Démarrer la capture") }
                Text(
                    "Niveaux de prise en charge :\n" +
                        "• A. Flux interne Sonic Sphere (démo synthé, sinus, WAV) : fonctionne sans consentement spécial.\n" +
                        "• B. Sources externes compatibles : capture autorisée par Android et par l'application source, puis réinjection dans la sortie Sonic Sphere. Le son original continue d'être joué → écho et latence variable possibles.\n" +
                        "• C. Traitement système global : non disponible. Aucun root, aucun contournement de DRM, aucune interception des appels ou notifications.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
