package com.sonicsphere.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Design tokens of the Sonic Sphere dark premium theme. */
object SonicColors {
    val Graphite900 = Color(0xFF0B0F1A)
    val Graphite800 = Color(0xFF131A2B)
    val Graphite700 = Color(0xFF1C2438)
    val Graphite600 = Color(0xFF27324A)
    val Outline = Color(0xFF1F2A44)

    val Blue = Color(0xFF38BDF8)
    val Cyan = Color(0xFF22D3EE)
    val Violet = Color(0xFF8B5CF6)
    val Pink = Color(0xFFF472B6)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
}

private val SonicColorScheme = darkColorScheme(
    primary = SonicColors.Blue,
    onPrimary = Color(0xFF04121C),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = SonicColors.Violet,
    onSecondary = Color(0xFFF5F3FF),
    secondaryContainer = Color(0xFF2E1065),
    onSecondaryContainer = Color(0xFFEDE9FE),
    tertiary = SonicColors.Cyan,
    onTertiary = Color(0xFF042F2E),
    tertiaryContainer = Color(0xFF164E63),
    onTertiaryContainer = Color(0xFFCFFAFE),
    background = SonicColors.Graphite900,
    onBackground = SonicColors.TextPrimary,
    surface = SonicColors.Graphite800,
    onSurface = SonicColors.TextPrimary,
    surfaceVariant = SonicColors.Graphite700,
    onSurfaceVariant = SonicColors.TextSecondary,
    surfaceContainer = SonicColors.Graphite800,
    surfaceContainerHigh = SonicColors.Graphite700,
    surfaceContainerLow = Color(0xFF101827),
    outline = Color(0xFF334155),
    outlineVariant = SonicColors.Outline,
    error = SonicColors.Danger,
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    scrim = Color(0xCC000000),
)

private val SonicTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

@Composable
fun SonicSphereTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SonicColorScheme,
        typography = SonicTypography,
        content = content,
    )
}
