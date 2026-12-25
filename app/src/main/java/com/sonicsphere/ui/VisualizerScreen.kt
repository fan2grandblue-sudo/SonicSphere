package com.sonicsphere.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.sonicsphere.core.engine.EffectCategory
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerVis
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Mutable frame buffer filled from the real engine (spectrum + spatial sources). */
class VisualFrame {
    val spectrum = FloatArray(48)
    val sources = Array(6) { LayerVis() }
    var sourceCount: Int = 0
    var seq: Long = 0L
    var version by mutableStateOf(0L)

    fun update(hub: EngineHub) {
        hub.copySpectrum(spectrum)
        sourceCount = hub.copySources(sources)
        seq = hub.spectrumSeq
    }
}

fun sourceColor(type: EffectType): Color = when (type.category) {
    EffectCategory.SPATIAL -> SonicColors.Blue
    EffectCategory.TONE -> SonicColors.Cyan
    EffectCategory.DYNAMICS -> SonicColors.Warning
    EffectCategory.SPACE -> SonicColors.Violet
    EffectCategory.STEREO -> SonicColors.Pink
    EffectCategory.ADAPTIVE -> SonicColors.Success
}

/**
 * Real-time sphere visualizer. It only draws what the engine reports:
 * spatial sources (azimuth, elevation, distance) and the 48-band output spectrum.
 */
@Composable
fun SpatialVisualizer(
    hub: EngineHub,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    active: Boolean = true,
    playing: Boolean = true,
    lowPower: Boolean = false,
) {
    val frame = remember(hub) { VisualFrame() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Draw only while the screen is visible (RESUMED) and the engine is producing audio.
    LaunchedEffect(hub, active, lowPower, compact, lifecycleOwner) {
        if (!active) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                frame.update(hub)
                frame.version++
                delay(if (lowPower) 200L else if (compact) 55L else 33L)
            }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val version = frame.version
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val center = Offset(w / 2f, h / 2f)
            val radius = min(w, h) * 0.30f
            val pulseTime = version.toFloat() * 0.075f

            // Halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x4438BDF8), Color(0x1A8B5CF6), Color.Transparent),
                    center = center,
                    radius = radius * 1.55f,
                ),
                radius = radius * 1.55f,
                center = center,
            )

            // Wireframe sphere: latitudes then longitudes.
            drawCircle(color = Color(0x8838BDF8), radius = radius, center = center, style = Stroke(width = 2.dp.toPx()))
            drawCircle(color = Color(0x33FFFFFF), radius = radius * 0.62f, center = center, style = Stroke(width = 1.dp.toPx()))
            val latitudes = floatArrayOf(-60f, -30f, 0f, 30f, 60f)
            for (latDeg in latitudes) {
                val lat = latDeg * PI.toFloat() / 180f
                val rx = radius * cos(lat)
                val ry = rx * 0.26f
                val cy = center.y - radius * sin(lat) * 0.92f
                drawOval(
                    color = Color(0x2EFFFFFF),
                    topLeft = Offset(center.x - rx, cy - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            for (k in 1..3) {
                val rx = radius * k / 4f
                drawOval(
                    color = Color(0x1FFFFFFF),
                    topLeft = Offset(center.x - rx, center.y - radius),
                    size = Size(rx * 2f, radius * 2f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            // Orbit guides for moving layers actually present.
            var hasOrbit = false
            for (i in 0 until frame.sourceCount) {
                val t = frame.sources[i].type
                if (t == EffectType.ORBIT_4D || t == EffectType.ORBIT_8D || t == EffectType.LAYER_16D) hasOrbit = true
            }
            if (hasOrbit) {
                drawOval(
                    color = Color(0x3338BDF8),
                    topLeft = Offset(center.x - radius * 0.92f, center.y - radius * 0.26f),
                    size = Size(radius * 1.84f, radius * 0.52f),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }

            // Spectrum ring (48 real bands from the engine output).
            val bars = frame.spectrum.size
            val inner = radius * 1.14f
            val maxLen = radius * if (compact) 0.42f else 0.48f
            for (k in 0 until bars) {
                val level = frame.spectrum[k].coerceIn(0f, 1f)
                val angle = (k.toFloat() / bars) * 2f * PI.toFloat() - PI.toFloat() / 2f
                val ca = cos(angle)
                val sa = sin(angle)
                val r0 = inner + 2.dp.toPx()
                val r1 = r0 + level * maxLen
                val c = lerp(SonicColors.Blue, SonicColors.Violet, k.toFloat() / (bars - 1).toFloat())
                drawLine(
                    color = c.copy(alpha = 0.9f),
                    start = Offset(center.x + ca * r0, center.y + sa * r0),
                    end = Offset(center.x + ca * r1, center.y + sa * r1),
                    strokeWidth = (if (compact) 2.dp else 3.dp).toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Real sources only (never invented).
            for (i in 0 until frame.sourceCount) {
                val s = frame.sources[i]
                val color = sourceColor(s.type)
                val az = s.azimuthRad
                val lateral = sin(az)
                val frontBack = cos(az)
                val dist = s.distance.coerceIn(0f, 1f)
                val spread = radius * (0.92f - 0.28f * dist)
                val x = center.x + lateral * spread
                val y = center.y - s.elevation.coerceIn(-1f, 1f) * radius * 0.56f - frontBack * radius * 0.10f * (1f - dist)
                val base = (if (compact) 8.dp else 12.dp).toPx() * (1f - 0.35f * dist)
                val pulse = 0.78f + 0.22f * sin(pulseTime * 1.6f + i * 1.7f)
                val pos = Offset(x, y)
                drawLine(color = color.copy(alpha = 0.28f), start = center, end = pos, strokeWidth = 1.dp.toPx())
                drawCircle(color = color.copy(alpha = 0.20f), radius = base * 2.2f * pulse, center = pos)
                drawCircle(color = color.copy(alpha = 0.60f), radius = base * 1.3f, center = pos)
                drawCircle(color = Color.White, radius = base * 0.42f, center = pos)
            }
        }

        if (!playing) {
            Surface(color = Color(0xCC0B0F1A), shape = RoundedCornerShape(14.dp)) {
                Text(
                    "En pause — aucun flux traité",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = SonicColors.Warning,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun VisualizerScreen(hub: EngineHub, state: HubState) {
    var light by remember { mutableStateOf(false) }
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
            SectionCard(
                title = "Sphère sonore",
                subtitle = "Spectre 48 bandes (30 Hz–18 kHz) et sources virtuelles du moteur réel",
            ) {
                SpatialVisualizer(
                    hub = hub,
                    modifier = Modifier.fillMaxWidth().height(330.dp),
                    compact = false,
                    active = state.playing && !state.bypass,
                    playing = state.playing,
                    lowPower = light || state.energyMode,
                )
                ToggleRow(
                    title = "Mode léger",
                    subtitle = "Réduit la fréquence de rendu visuel (5 images/s) pour épargner le CPU et la batterie.",
                    checked = light,
                    onCheckedChange = { light = it },
                )
                if (state.bypass) {
                    InfoBanner(
                        "Bypass actif : le signal original est renvoyé sans traitement, aucune source spatiale n'est calculée.",
                        color = SonicColors.Warning,
                    )
                } else if (!state.playing) {
                    InfoBanner(
                        "En pause — aucun flux traité. Démarrez la lecture depuis l'accueil pour voir le spectre et les sources bouger.",
                        color = SonicColors.Warning,
                    )
                }
            }

            SectionCard(title = "Sources & couches actives", accent = SonicColors.Violet) {
                val spatialCount = activeLayers.count { it.type.isSpatialStage }
                StatRow("Source sonore", state.sourceKind.label)
                StatRow("Mode", state.activeModeName)
                StatRow("Sources spatiales actives", spatialCount.toString())
                StatRow("Mouvement", if (moving) "Oui (trajectoire en cours)" else "Non (rendu statique)")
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
                    "Le visualiseur ne crée aucune source artificielle : sans couche spatiale active, seule la sphère et le spectre sont affichés.",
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
