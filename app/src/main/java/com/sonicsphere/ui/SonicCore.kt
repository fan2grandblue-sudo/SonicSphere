package com.sonicsphere.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.sonicsphere.core.engine.EffectCategory
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerVis
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The six selectable real-time visualizers. */
enum class VisualizerKind(val key: String, val label: String, val tagline: String) {
    SONIC_CORE("sonic_core", "Sonic Core", "Sphère noire liquide réactive au flux réel"),
    WAVEFORM("waveform", "Waveform", "Forme d'onde réelle du flux de sortie"),
    SPECTRUM("spectrum", "Spectrum", "Spectre 48 bandes du moteur"),
    PARTICLES("particles", "Particle Field", "Champ de particules porté par le spectre"),
    ORBITAL("orbital", "Orbital", "Sources spatiales réelles en orbite"),
    NEURAL("neural", "Neural", "Réseau lumineux activé par les bandes");

    companion object {
        fun fromKey(key: String?): VisualizerKind = entries.firstOrNull { it.key == key } ?: SONIC_CORE
    }
}

/** Rendering profile of the visualizers (never changes the audio DSP). */
enum class VisualMode(val key: String, val label: String, val detail: String) {
    DETAILED("detailed", "Détaillé", "Rendu complet, jusqu'à 60 images/s."),
    LIGHT("light", "Léger", "Rendu simplifié, environ 10 images/s : moins de CPU et de batterie."),
    OFF("off", "Désactivé", "Aucune animation : le noyau reste affiché en veille, le moteur audio continue.");

    companion object {
        fun fromKey(key: String?): VisualMode = entries.firstOrNull { it.key == key } ?: DETAILED
    }
}

/** Mutable frame buffer filled from the real engine (lock-free copies on the UI thread). */
class VisualFrame {
    val spectrum = FloatArray(48)
    val wave = FloatArray(256)
    val sources = Array(6) { LayerVis() }
    var sourceCount: Int = 0
    var seq: Long = 0L
    var waveSeq: Long = 0L
    var version by mutableStateOf(0L)
    // Animation clock and reusable neural-network scratch buffers (no per-frame allocations).
    var animTime: Float = 0f
    val neuralInner = Array(18) { Offset.Zero }
    val neuralOuter = Array(18) { Offset.Zero }
    val neuralInnerAct = FloatArray(18)
    val neuralOuterAct = FloatArray(18)

    fun update(hub: EngineHub) {
        hub.copySpectrum(spectrum)
        hub.copyWaveform(wave)
        sourceCount = hub.copySources(sources)
        seq = hub.spectrumSeq
        waveSeq = hub.waveSeq
    }

    /** Clears stale audio data when playback stops so paused views never look live. */
    fun clearAudio() {
        spectrum.fill(0f)
        wave.fill(0f)
        sourceCount = 0
    }

    /** True when the engine has published at least one real analysis frame since [mark]. */
    fun hasDataSince(mark: Long): Boolean = seq != mark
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
 * Sonic Core and the five other visualizers. All of them draw only real engine
 * data (spectrum, decimated waveform, spatial sources, output levels). When no
 * stream is playing the view stays idle; nothing is simulated from fake audio.
 *
 * The audio thread is never touched: frames are copied lock-free from the
 * published buffers and drawing happens on the UI thread only.
 */
@Composable
fun SonicCoreView(
    hub: EngineHub,
    state: HubState,
    kind: VisualizerKind,
    modifier: Modifier = Modifier,
    visualMode: VisualMode = VisualMode.fromKey(state.visualMode),
    treatmentKey: String = "",
    showIdleBadge: Boolean = true,
) {
    val frame = remember(hub) { VisualFrame() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val playing = state.playing
    val energySaving = state.energyMode
    var autoLight by remember { mutableStateOf(false) }
    var avgFrameMs by remember { mutableFloatStateOf(16f) }
    var slowFrames by remember { mutableStateOf(0) }
    var flare by remember { mutableFloatStateOf(0f) }
    var lastTreatment by remember { mutableStateOf(treatmentKey) }
    val latestTreatment by rememberUpdatedState(treatmentKey)
    val latestPlaying by rememberUpdatedState(playing)

    val light = visualMode == VisualMode.LIGHT || energySaving || autoLight
    val animationsOn = visualMode != VisualMode.OFF

    LaunchedEffect(hub, kind, visualMode, energySaving, lifecycleOwner) {
        if (!animationsOn) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastFrameNanos = 0L
            var lastUpdateNanos = 0L
            // While paused the engine publishes nothing: slow cadence, no fake movement.
            while (isActive) {
                withFrameNanos { now ->
                    if (lastFrameNanos != 0L) {
                        val ms = (now - lastFrameNanos) / 1_000_000f
                        avgFrameMs = avgFrameMs * 0.9f + ms * 0.1f
                        if (avgFrameMs > 42f) slowFrames++ else if (slowFrames > 0) slowFrames--
                        if (slowFrames > 45 && !autoLight) autoLight = true
                    }
                    lastFrameNanos = now
                    val interval = when {
                        !latestPlaying -> 250_000_000L
                        light || autoLight -> 100_000_000L
                        else -> 16_000_000L
                    }
                    if (lastUpdateNanos == 0L || now - lastUpdateNanos >= interval) {
                        val dt = if (lastUpdateNanos == 0L) 0f else (now - lastUpdateNanos) / 1_000_000_000f
                        lastUpdateNanos = now
                        frame.update(hub)
                        if (latestPlaying) frame.animTime += dt else frame.clearAudio()
                        frame.version++
                        if (latestTreatment != lastTreatment) {
                            lastTreatment = latestTreatment
                            flare = 1f
                        } else if (flare > 0.001f) {
                            flare *= 0.93f
                        }
                    }
                }
            }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Reading version / flare here invalidates only the draw phase.
            val version = frame.version
            val f = flare
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val time = if (playing) frame.animTime else 0f
            @Suppress("UNUSED_VARIABLE") val unusedVersion = version
            val levels = state.levels
            val peak = levels.peak.coerceIn(0f, 1.5f)
            val rms = (levels.rms * 4f).coerceIn(0f, 1f)
            when (kind) {
                VisualizerKind.SONIC_CORE -> drawSonicCore(frame, time, peak, rms, f, light || !playing, state)
                VisualizerKind.WAVEFORM -> drawWaveform(frame, time, rms, light)
                VisualizerKind.SPECTRUM -> drawSpectrum(frame, time, rms, light)
                VisualizerKind.PARTICLES -> drawParticles(frame, time, rms, light)
                VisualizerKind.ORBITAL -> drawOrbital(frame, time, rms, light)
                VisualizerKind.NEURAL -> drawNeural(frame, time, rms, light)
            }
        }
        if (!animationsOn && showIdleBadge) {
            Badge("Animations désactivées · moteur audio actif", SonicColors.TextSecondary)
        } else if (!state.playing && showIdleBadge) {
            Badge("En veille · aucun flux audio traité", SonicColors.Warning)
        }
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Surface(color = Color(0xCC070A12), shape = RoundedCornerShape(14.dp)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// ---------------------------------------------------------------------------- Sonic Core

private fun DrawScope.drawSonicCore(frame: VisualFrame, time: Float, peak: Float, rms: Float, flare: Float, calm: Boolean, state: HubState) {
    val primary = SonicColors.Blue
    val secondary = SonicColors.Violet
    val w = size.width
    val h = size.height
    val c = Offset(w / 2f, h / 2f)
    val baseR = min(w, h) * 0.27f
    val spec = frame.spectrum
    val live = if (calm) 0f else 1f
    val bass = bandAvg(spec, 0, 6) * live
    val mid = bandAvg(spec, 10, 28) * live
    val high = bandAvg(spec, 34, 48) * live
    val energy = ((rms * 0.6f + peak * 0.4f) * live).coerceIn(0f, 1f)
    val breathe = 1f + 0.035f * sin(time * 1.3f) * (0.4f + energy)
    val radius = baseR * breathe * (1f + 0.10f * bass)

    // Outer halo driven by the output level.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                primary.copy(alpha = 0.30f * energy + 0.06f),
                secondary.copy(alpha = 0.16f * energy + 0.03f),
                Color.Transparent,
            ),
            center = c, radius = baseR * 2.15f,
        ),
        radius = baseR * 2.15f, center = c,
    )

    // Bass ripples.
    if (!calm) {
        for (k in 0 until 3) {
            val phase = ((time * 0.30f + k / 3f) % 1f)
            val rr = baseR * (1.05f + phase * 0.95f)
            drawCircle(
                color = primary.copy(alpha = (1f - phase) * (0.10f + 0.32f * bass)),
                radius = rr, center = c, style = Stroke(width = (2.2f - 1.2f * phase).dp.toPx()),
            )
        }
    }

    // Slow halo arcs: rotation speed and count follow the active treatment.
    val sources = frame.sources
    var orbitCount = 0
    var has16d = false
    var hasImmersive = false
    for (i in 0 until frame.sourceCount) {
        val t = sources[i].type
        if (t == EffectType.ORBIT_4D || t == EffectType.ORBIT_8D || t == EffectType.LAYER_16D) orbitCount++
        if (t == EffectType.LAYER_16D) has16d = true
        if (t == EffectType.IMMERSIVE) hasImmersive = true
    }
    val automation = state.automation
    val ringSpeed = 0.22f + 0.16f * orbitCount + if (automation == "SMART") 0.1f else 0f
    if (!calm) {
        val rings = if (has16d) 4 else if (orbitCount > 0) 2 else 1
        for (k in 0 until rings) {
            val rr = baseR * (1.32f + 0.14f * k)
            val start = time * ringSpeed * 57.29578f * (if (k % 2 == 0) 1f else -0.7f) + k * 63f
            val sweep = 70f + 50f * energy
            drawArc(
                color = (if (k % 2 == 0) primary else secondary).copy(alpha = 0.22f + 0.50f * energy),
                startAngle = start, sweepAngle = sweep, useCenter = false,
                topLeft = Offset(c.x - rr, c.y - rr), size = Size(rr * 2f, rr * 2f),
                style = Stroke(width = (1.8f + 1.2f * energy).dp.toPx(), cap = StrokeCap.Round),
            )
        }
        if (hasImmersive) {
            drawOval(
                color = secondary.copy(alpha = 0.20f + 0.35f * energy),
                topLeft = Offset(c.x - baseR * 1.75f, c.y - baseR * 0.42f),
                size = Size(baseR * 3.5f, baseR * 0.84f),
                style = Stroke(width = 1.4.dp.toPx()),
            )
        }
    }

    // Liquid black sphere: 64-point deformed outline from real spectrum bands.
    val points = 64
    val path = Path()
    for (i in 0 until points) {
        val a = (i.toFloat() / points) * 2f * PI.toFloat()
        val band = spec[(i * 3) % spec.size] * live
        val wave = 0.075f * bass * sin(4f * a + time * 2.1f) +
            0.055f * mid * sin(7f * a - time * 1.4f) +
            0.05f * band * sin(3f * a + i * 0.7f + time)
        val waveSharp = (wave + 0.035f * high * sin(11f * a + time * 2.6f)) * live
        val rr = radius * (1f + waveSharp + 0.03f * band)
        val x = c.x + cos(a) * rr
        val y = c.y + sin(a) * rr
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    // Dark liquid fill with a soft top-left highlight.
    drawPath(
        path,
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF2A3654), Color(0xFF10182A), Color(0xFF04060C)),
            center = Offset(c.x - radius * 0.35f, c.y - radius * 0.42f),
            radius = radius * 1.9f,
        ),
    )
    // Spectral rim.
    drawPath(
        path,
        brush = Brush.sweepGradient(
            colors = listOf(primary, secondary, Color(0x22FFFFFF), primary.copy(alpha = 0.6f), primary),
            center = c,
        ),
        style = Stroke(width = (2f + 1.6f * energy).dp.toPx()),
    )
    // Inner energy: soft glow at the centre, amplified by bass.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(primary.copy(alpha = 0.45f * energy + 0.12f * bass), primary.copy(alpha = 0.10f), Color.Transparent),
            center = c, radius = radius * 0.78f,
        ),
        radius = radius * 0.78f, center = c,
    )
    // Standing waves across the core (frequency content).
    if (!calm) {
        for (k in 0 until 4) {
            val y = c.y - radius * 0.45f + k * radius * 0.30f
            val amp = radius * 0.06f * (0.4f + mid + high)
            val p = Path()
            val seg = 28
            val chord = sqrt((radius * radius - (y - c.y) * (y - c.y)).coerceAtLeast(0f)) * 0.86f
            for (i in 0..seg) {
                val t = i.toFloat() / seg
                val x = c.x - chord + 2f * chord * t
                val yy = y + sin(t * PI.toFloat() * 4f + time * (1.6f + k * 0.35f) + k) * amp
                if (i == 0) p.moveTo(x, yy) else p.lineTo(x, yy)
            }
            drawPath(p, color = lerp(primary, secondary, k / 3f).copy(alpha = 0.20f + 0.35f * mid), style = Stroke(width = 1.2.dp.toPx()))
        }
    }

    // Real spatial sources positioned on a flattened orbit around the core.
    for (i in 0 until frame.sourceCount) {
        val s = sources[i]
        val col = sourceColor(s.type)
        val az = s.azimuthRad
        val dist = s.distance.coerceIn(0f, 1f)
        val rx = baseR * (1.28f + 0.55f * dist)
        val ry = baseR * (0.36f + 0.14f * dist)
        val px = c.x + sin(az) * rx
        val py = c.y - s.elevation.coerceIn(-1f, 1f) * baseR * 0.62f - cos(az) * ry
        drawLine(col.copy(alpha = 0.16f), start = c, end = Offset(px, py), strokeWidth = 1.dp.toPx())
        val dotR = (3.2f + 2.8f * energy) * (1f - 0.3f * dist)
        drawCircle(col.copy(alpha = 0.22f), radius = dotR * 2.6f, center = Offset(px, py))
        drawCircle(col, radius = dotR.dp.toPx() * 0.45f, center = Offset(px, py))
        drawCircle(Color.White.copy(alpha = 0.85f), radius = dotR.dp.toPx() * 0.18f, center = Offset(px, py))
    }

    // Automation aura: MIX (violet arcs) / SMART (green dots).
    if (!calm && automation == "MIX") {
        rotate(time * 24f, c) {
            drawArc(secondary.copy(alpha = 0.55f), -30f, 90f, false, Offset(c.x - baseR * 1.5f, c.y - baseR * 1.5f), Size(baseR * 3f, baseR * 3f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            drawArc(primary.copy(alpha = 0.45f), 150f, 70f, false, Offset(c.x - baseR * 1.62f, c.y - baseR * 1.62f), Size(baseR * 3.24f, baseR * 3.24f), style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round))
        }
    } else if (!calm && automation == "SMART") {
        for (k in 0 until 8) {
            val a = k / 8f * 2f * PI.toFloat() + time * 0.5f
            val rr = baseR * (1.42f + 0.06f * sin(time * 2f + k))
            drawCircle(SonicColors.Success.copy(alpha = 0.35f + 0.45f * energy), radius = 2.dp.toPx(), center = Offset(c.x + cos(a) * rr, c.y + sin(a) * rr))
        }
    }

    // Head tracking indicator: the tick follows the applied yaw offset.
    if (state.headEnabled && state.headEffectiveMethod.key == "phone_sensor") {
        val yawRad = Math.toRadians(state.headYawDeg.toDouble()).toFloat()
        val rr = baseR * 1.86f
        val px = c.x + sin(yawRad) * rr
        val py = c.y - cos(yawRad) * rr * 0.35f
        drawCircle(SonicColors.Cyan, radius = 3.dp.toPx(), center = Offset(px, py))
    }

    // Flare when the profile / treatment changes.
    if (flare > 0.01f) {
        val rr = baseR * (1.2f + (1f - flare) * 1.4f)
        drawCircle(primary.copy(alpha = 0.55f * flare), radius = rr, center = c, style = Stroke(width = (3f * flare + 0.5f).dp.toPx()))
        drawCircle(Color.White.copy(alpha = 0.35f * flare), radius = radius * 1.02f, center = c, style = Stroke(width = 1.5.dp.toPx()))
    }
}

// ---------------------------------------------------------------------------- Waveform

private fun DrawScope.drawWaveform(frame: VisualFrame, time: Float, rms: Float, light: Boolean) {
    val primary = SonicColors.Blue
    val secondary = SonicColors.Violet
    val w = size.width
    val h = size.height
    val midY = h / 2f
    val wave = frame.wave
    val n = wave.size
    val gain = 1.8f + 1.4f * rms
    val halfH = h * 0.30f

    // Reference lines.
    for (k in -2..2) {
        val y = midY + k * halfH / 2f
        drawLine(Color(0x14FFFFFF), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
    }
    val p = Path()
    val glow = Path()
    val count = if (light) 96 else 192
    for (i in 0 until count) {
        val idx = (i * (n - 1)) / (count - 1)
        val x = i.toFloat() / (count - 1) * w
        val v = (wave[idx] * gain).coerceIn(-1f, 1f)
        val y = midY - v * halfH
        if (i == 0) { p.moveTo(x, y); glow.moveTo(x, y) } else { p.lineTo(x, y); glow.lineTo(x, y) }
    }
    drawPath(glow, color = primary.copy(alpha = 0.22f), style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round))
    drawPath(p, brush = Brush.horizontalGradient(listOf(primary, secondary, SonicColors.Cyan)), style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
    // Subtle moving scan cursor to show the stream is live.
    val cursorX = ((time * 0.22f) % 1f) * w
    drawLine(primary.copy(alpha = 0.25f), Offset(cursorX, h * 0.14f), Offset(cursorX, h * 0.86f), strokeWidth = 1.2.dp.toPx())
}

// ---------------------------------------------------------------------------- Spectrum

private fun DrawScope.drawSpectrum(frame: VisualFrame, time: Float, rms: Float, light: Boolean) {
    val primary = SonicColors.Blue
    val secondary = SonicColors.Violet
    val top = size.height * 0.12f
    val bottom = size.height * 0.86f
    val usable = bottom - top
    val spec = frame.spectrum
    val bars = spec.size
    val step = size.width / bars
    val barW = step * 0.62f
    val offset = (step - barW) / 2f
    // Baseline.
    drawLine(Color(0x22FFFFFF), Offset(0f, bottom + 1f), Offset(size.width, bottom + 1f), strokeWidth = 1f)
    // Grid lines.
    for (k in 1..3) {
        val y = bottom - usable * k / 3f
        drawLine(Color(0x10FFFFFF), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }
    for (i in 0 until bars) {
        val level = spec[i].coerceIn(0f, 1f)
        val barH = (0.06f + 0.94f * level) * usable
        val x = i * step + offset
        val col = when {
            i < bars / 3 -> lerp(primary, SonicColors.Cyan, i / (bars / 3f))
            i < 2 * bars / 3 -> lerp(SonicColors.Cyan, secondary, (i - bars / 3f) / (bars / 3f))
            else -> lerp(secondary, SonicColors.Pink, (i - 2 * bars / 3f) / (bars / 3f))
        }
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(col, col.copy(alpha = 0.45f)), startY = bottom - barH, endY = bottom),
            topLeft = Offset(x, bottom - barH), size = Size(barW, barH),
            cornerRadius = CornerRadius(barW * 0.35f, barW * 0.35f),
        )
        // Cap highlight on the strongest bands.
        if (level > 0.55f) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.65f),
                topLeft = Offset(x, bottom - barH - 4.dp.toPx()), size = Size(barW, 2.5.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            )
        }
        // Faint reflection.
        if (!light) {
            val reflH = barH * 0.18f
            drawRoundRect(
                color = col.copy(alpha = 0.14f),
                topLeft = Offset(x, bottom + 3.dp.toPx()), size = Size(barW, reflH),
                cornerRadius = CornerRadius(barW * 0.35f, barW * 0.35f),
            )
        }
    }
    // Low / high energy line: tiny live marker, tied to RMS only for brightness.
    val scanX = ((time * 0.3f) % 1f) * size.width
    drawLine(primary.copy(alpha = 0.18f + 0.25f * rms), Offset(scanX, top - 8.dp.toPx()), Offset(scanX, bottom), strokeWidth = 1.dp.toPx())
}

// ---------------------------------------------------------------------------- Shared helpers

/** Average of spec[from until to] without allocating a sub-array on each frame. */
private fun bandAvg(spec: FloatArray, from: Int, to: Int): Float {
    var sum = 0f
    var n = 0
    var i = from
    while (i < to && i < spec.size) {
        sum += spec[i]
        n++
        i++
    }
    return if (n == 0) 0f else sum / n
}

// ---------------------------------------------------------------------------- Particle Field

private class ParticleSeed(val count: Int) {
    val angle = FloatArray(count) { it * 2.399963f }
    val radius = FloatArray(count) { 0.18f + 0.62f * ((it * 0.6180339f) % 1f) }
    val speed = FloatArray(count) { 0.10f + 0.35f * (((it * 0.7548777f) % 1f)) }
    val size = FloatArray(count) { 1.6f + 3.4f * ((it * 0.381966f) % 1f) }
    val band = IntArray(count) { (it * 7) % 48 }
    val dir = FloatArray(count) { if (it % 3 == 0) -1f else 1f }
}

private fun DrawScope.drawParticles(frame: VisualFrame, time: Float, rms: Float, light: Boolean) {
    val primary = SonicColors.Blue
    val secondary = SonicColors.Violet
    val c = Offset(size.width / 2f, size.height / 2f)
    val maxR = min(size.width, size.height) * 0.46f
    val spec = frame.spectrum
    val seeds = rememberParticleSeeds()
    val count = if (light) seeds.count / 2 else seeds.count
    // Ambient core glow.
    drawCircle(
        brush = Brush.radialGradient(listOf(primary.copy(alpha = 0.10f + 0.22f * rms), secondary.copy(alpha = 0.05f), Color.Transparent), center = c, radius = maxR * 1.2f),
        radius = maxR * 1.2f, center = c,
    )
    drawCircle(primary.copy(alpha = 0.25f + 0.35f * rms), radius = 2.dp.toPx(), center = c)
    for (i in 0 until count) {
        val act = spec[seeds.band[i]].coerceIn(0f, 1f)
        val a = seeds.angle[i] + time * seeds.speed[i] * seeds.dir[i] * (0.6f + 1.8f * act)
        val r = maxR * (seeds.radius[i] * (0.86f + 0.20f * act) + 0.05f * sin(time * 1.7f + i))
        val pos = Offset(c.x + cos(a) * r, c.y + sin(a) * r)
        val col = lerp(primary, secondary, seeds.band[i] / 47f)
        val rad = seeds.size[i].dp.toPx() * (0.55f + 0.75f * act)
        drawLine(col.copy(alpha = 0.06f + 0.14f * act), start = c, end = pos, strokeWidth = 1f)
        drawCircle(col.copy(alpha = 0.12f + 0.25f * act), radius = rad * 2.4f, center = pos)
        drawCircle(col.copy(alpha = 0.45f + 0.5f * act), radius = rad, center = pos)
        if (act > 0.72f) drawCircle(Color.White.copy(alpha = 0.75f), radius = rad * 0.32f, center = pos)
    }
}

private fun rememberParticleSeeds(): ParticleSeed = PARTICLE_SEEDS
private val PARTICLE_SEEDS = ParticleSeed(96)

// ---------------------------------------------------------------------------- Orbital

private fun DrawScope.drawOrbital(frame: VisualFrame, time: Float, rms: Float, light: Boolean) {
    val primary = SonicColors.Blue
    val secondary = SonicColors.Violet
    val c = Offset(size.width / 2f, size.height / 2f)
    val baseR = min(size.width, size.height) * 0.25f
    val spec = frame.spectrum
    val bass = bandAvg(spec, 0, 6)
    val energy = (rms * 0.5f + bass * 0.5f).coerceIn(0f, 1f)

    // Star core.
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFFFF7D6).copy(alpha = 0.85f), primary.copy(alpha = 0.35f), Color.Transparent), center = c, radius = baseR * 0.9f),
        radius = baseR * 0.9f, center = c,
    )
    // Concentric orbit guides.
    val rings = if (light) 2 else 3
    for (k in 0 until rings) {
        val rx = baseR * (1.25f + 0.38f * k)
        val ry = rx * 0.40f
        rotate(-12f + k * 9f, c) {
            drawOval(
                color = (if (k % 2 == 0) primary else secondary).copy(alpha = 0.20f + 0.20f * energy),
                topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }
    }
    // Real spatial sources: azimuth, elevation and distance drive their position.
    if (frame.sourceCount == 0) {
        // No spatial source: show only real spectrum-driven pulse rings around the star.
        for (k in 0 until 3) {
            val phase = ((time * 0.35f + k / 3f) % 1f)
            drawCircle(primary.copy(alpha = (1f - phase) * 0.25f * (0.3f + bass)), radius = baseR * (0.5f + phase * 1.5f), center = c, style = Stroke(width = 1.5.dp.toPx()))
        }
        return
    }
    for (i in 0 until frame.sourceCount) {
        val s = frame.sources[i]
        val col = sourceColor(s.type)
        val az = s.azimuthRad
        val dist = s.distance.coerceIn(0f, 1f)
        val rx = baseR * (1.25f + 0.55f * dist)
        val ry = rx * 0.42f
        val elev = s.elevation.coerceIn(-1f, 1f)
        val tilt = Math.toRadians((-12.0 + 9.0 * (i % 3)).toDouble()).toFloat()
        // Point on the tilted orbit ellipse.
        val ox = sin(az) * rx
        val oy = -cos(az) * ry - elev * baseR * 0.55f
        val px = c.x + ox * cos(tilt) - oy * sin(tilt)
        val py = c.y + ox * sin(tilt) + oy * cos(tilt)
        val dotR = (4.5f + 3.5f * energy) * (1f - 0.3f * dist)
        drawLine(col.copy(alpha = 0.25f), start = c, end = Offset(px, py), strokeWidth = 1.dp.toPx())
        drawCircle(col.copy(alpha = 0.20f), radius = dotR.dp.toPx() * 2.3f, center = Offset(px, py))
        drawCircle(col, radius = dotR.dp.toPx() * 0.55f, center = Offset(px, py))
        drawCircle(Color.White, radius = dotR.dp.toPx() * 0.22f, center = Offset(px, py))
    }
}

// ---------------------------------------------------------------------------- Neural

private fun DrawScope.drawNeural(frame: VisualFrame, time: Float, rms: Float, light: Boolean) {
    val primary = SonicColors.Blue
    val secondary = SonicColors.Violet
    val c = Offset(size.width / 2f, size.height / 2f)
    val maxR = min(size.width, size.height) * 0.42f
    val spec = frame.spectrum
    val innerCount = 12
    val outerCount = 18
    val inner = frame.neuralInner
    val outer = frame.neuralOuter
    val innerAct = frame.neuralInnerAct
    val outerAct = frame.neuralOuterAct
    for (i in 0 until innerCount) {
        val a = i.toFloat() / innerCount * 2f * PI.toFloat() - PI.toFloat() / 2f + time * 0.05f
        inner[i] = Offset(c.x + cos(a) * maxR * 0.48f, c.y + sin(a) * maxR * 0.48f)
        innerAct[i] = spec[(i * 4) % 48].coerceIn(0f, 1f)
    }
    for (i in 0 until outerCount) {
        val a = i.toFloat() / outerCount * 2f * PI.toFloat() - PI.toFloat() / 2f - time * 0.03f
        outer[i] = Offset(c.x + cos(a) * maxR, c.y + sin(a) * maxR)
        outerAct[i] = spec[(i * 48 / outerCount + 6) % 48].coerceIn(0f, 1f)
    }
    // Connections: inner ring neighbours + inner to outer.
    for (i in 0 until innerCount) {
        val a = innerAct[i]
        val next = inner[(i + 1) % innerCount]
        drawLine(primary.copy(alpha = 0.10f + 0.35f * a), inner[i], next, strokeWidth = 1.dp.toPx())
        val links = if (light) 1 else 2
        for (k in 0 until links) {
            val j = (i * 3 + k * 9) % outerCount
            val strength = (a + outerAct[j]) * 0.5f
            drawLine(secondary.copy(alpha = 0.06f + 0.34f * strength), inner[i], outer[j], strokeWidth = (0.8f + strength).dp.toPx())
            // Traveling pulse on strong connections (real band activation).
            if (strength > 0.35f && !light) {
                val p = ((time * (0.35f + strength * 0.9f) + i * 0.13f + k * 0.5f) % 1f)
                val px = inner[i].x + (outer[j].x - inner[i].x) * p
                val py = inner[i].y + (outer[j].y - inner[i].y) * p
                drawCircle(Color.White.copy(alpha = 0.30f + 0.6f * strength), radius = 1.8.dp.toPx(), center = Offset(px, py))
            }
        }
    }
    for (i in 0 until outerCount) {
        val j = (i + 1) % outerCount
        val s = (outerAct[i] + outerAct[j]) * 0.5f
        drawLine(secondary.copy(alpha = 0.08f + 0.25f * s), outer[i], outer[j], strokeWidth = 1.dp.toPx())
    }
    // Center node.
    drawCircle(
        brush = Brush.radialGradient(listOf(primary.copy(alpha = 0.35f + 0.35f * rms), Color.Transparent), center = c, radius = maxR * 0.42f),
        radius = maxR * 0.42f, center = c,
    )
    drawCircle(primary.copy(alpha = 0.85f), radius = (4f + 3f * rms).dp.toPx(), center = c)
    // Nodes.
    for (i in 0 until innerCount) {
        val act = innerAct[i]
        val col = lerp(primary, SonicColors.Cyan, act)
        drawCircle(col.copy(alpha = 0.22f + 0.3f * act), radius = (6f + 5f * act).dp.toPx(), center = inner[i])
        drawCircle(col, radius = (2.6f + 2.2f * act).dp.toPx(), center = inner[i])
    }
    for (i in 0 until outerCount) {
        val act = outerAct[i]
        val col = lerp(secondary, SonicColors.Pink, act)
        drawCircle(col.copy(alpha = 0.18f + 0.28f * act), radius = (5.5f + 5f * act).dp.toPx(), center = outer[i])
        drawCircle(col, radius = (2.2f + 2.4f * act).dp.toPx(), center = outer[i])
    }
}
