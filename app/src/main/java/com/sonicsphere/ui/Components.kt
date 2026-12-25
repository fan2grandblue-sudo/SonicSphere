package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonicsphere.core.engine.ParamSpec
import kotlin.math.abs
import kotlin.math.roundToInt

fun formatDb(v: Float): String = (if (v >= 0f) "+" else "") + "%.1f dB".format(v)

/** Human readable value of an effect parameter, with its unit. */
fun formatParamValue(spec: ParamSpec, value: Float): String {
    if (spec.stepCount == 2) return if (value >= 0.5f) "Oui" else "Non"
    return when {
        spec.key == "ceiling" -> "${(value * 100).roundToInt()} %"
        spec.key == "phase" -> "${(value * 360).roundToInt()}°"
        spec.unit == "Hz" -> if (value < 1f) "%.2f Hz".format(value) else "${value.roundToInt()} Hz"
        spec.unit == "rad" -> "%.2f rad".format(value)
        spec.max - spec.min <= 2f && spec.unit.isEmpty() -> "%.2f".format(value)
        spec.unit.isNotEmpty() -> {
            val num = if (spec.max - spec.min <= 20f) "%.1f".format(value) else value.roundToInt().toString()
            "$num ${spec.unit}"
        }
        else -> if (abs(value) >= 10f) value.roundToInt().toString() else "%.2f".format(value)
    }
}

@Composable
fun GradientBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(Color(0xFF0B0F1A), Color(0xFF101A2E), Color(0xFF0B0F1A))
            )
        ),
        content = content,
    )
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    accent: Color = SonicColors.Blue,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = SonicColors.Graphite800,
        border = BorderStroke(1.dp, SonicColors.Outline),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .width(4.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accent)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            color = SonicColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        }
                    }
                }
            }
            content()
        }
    }
}

@Composable
fun StatPill(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = SonicColors.TextPrimary) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SonicColors.Graphite700,
        border = BorderStroke(1.dp, SonicColors.Outline),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor, maxLines = 1)
        }
    }
}

@Composable
fun StatRow(name: String, value: String, modifier: Modifier = Modifier, valueColor: Color = SonicColors.TextPrimary) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelMedium, color = valueColor, textAlign = TextAlign.End)
    }
}

/** Small coloured badge used for status chips. */
@Composable
fun PillBadge(text: String, color: Color = SonicColors.Blue, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
fun LevelMeter(level: Float, modifier: Modifier = Modifier, color: Color = SonicColors.Blue) {
    val fraction = level.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(SonicColors.Graphite700)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
    }
}

@Composable
fun InfoBanner(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = SonicColors.Blue,
    icon: ImageVector = Icons.Default.Info,
) {
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = color.copy(alpha = 0.10f), border = BorderStroke(1.dp, color.copy(alpha = 0.35f))) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary)
        }
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth().padding(vertical = 10.dp),
        style = MaterialTheme.typography.bodySmall,
        color = SonicColors.TextSecondary,
        textAlign = TextAlign.Center,
    )
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = if (enabled) SonicColors.TextPrimary else SonicColors.TextSecondary)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
fun ParamSliderRow(
    spec: ParamSpec,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val v = value.coerceIn(spec.min, spec.max)
    if (spec.stepCount == 2) {
        ToggleRow(
            title = spec.label,
            checked = v >= 0.5f,
            onCheckedChange = { onValueChange(if (it) 1f else 0f) },
            modifier = modifier,
        )
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                spec.label,
                color = SonicColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Text(formatParamValue(spec, v), color = SonicColors.Blue, style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = v,
            onValueChange = { nv -> onValueChange(nv.coerceIn(spec.min, spec.max)) },
            valueRange = spec.min..spec.max,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChipRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = SonicColors.Blue,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 0.dp),
    ) {
        itemsIndexed(options) { index, option ->
            FilterChip(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                label = { Text(option, fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = SonicColors.Graphite700,
                    labelColor = SonicColors.TextSecondary,
                    selectedContainerColor = accent.copy(alpha = 0.22f),
                    selectedLabelColor = accent,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiChipRow(
    options: List<String>,
    selectedIndices: Set<Int>,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = SonicColors.Blue,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 0.dp),
    ) {
        itemsIndexed(options) { index, option ->
            FilterChip(
                selected = index in selectedIndices,
                onClick = { onToggle(index) },
                label = { Text(option, fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = SonicColors.Graphite700,
                    labelColor = SonicColors.TextSecondary,
                    selectedContainerColor = accent.copy(alpha = 0.22f),
                    selectedLabelColor = accent,
                ),
            )
        }
    }
}

/** A round status dot. */
@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(10.dp).clip(CircleShape).background(color))
}
