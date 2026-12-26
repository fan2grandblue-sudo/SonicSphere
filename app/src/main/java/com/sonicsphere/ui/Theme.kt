package com.sonicsphere.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Selectable accent identities. Only the luminous accents change; graphite bases stay sober. */
enum class AccentTheme(val key: String, val label: String, val primary: Color, val secondary: Color) {
    AZURE("azure", "Bleu électrique", Color(0xFF38BDF8), Color(0xFF8B5CF6)),
    NEBULA("nebula", "Violet nébuleuse", Color(0xFFA78BFA), Color(0xFF22D3EE)),
    CYAN("cyan", "Cyan holographique", Color(0xFF22D3EE), Color(0xFF60A5FA)),
    EMBER("ember", "Rose froid", Color(0xFFF472B6), Color(0xFF8B5CF6));

    companion object {
        fun fromKey(key: String?): AccentTheme = entries.firstOrNull { it.key == key } ?: AZURE
    }
}

/**
 * Design tokens of the Sonic Sphere dark premium theme.
 * [Blue] (primary accent) and [Violet] (secondary accent) are Compose state
 * getters, so every screen and canvas reacts when the user changes the accent.
 */
object SonicColors {
    private var accentState by mutableStateOf(AccentTheme.AZURE)

    val accent: AccentTheme get() = accentState
    fun setAccent(theme: AccentTheme) { accentState = theme }

    val Graphite900 = Color(0xFF070A12)
    val Graphite800 = Color(0xFF0E1422)
    val Graphite700 = Color(0xFF161F33)
    val Graphite600 = Color(0xFF1F2B44)
    val Outline = Color(0xFF1B2740)
    val SurfaceGlass = Color(0x99101828)

    val Blue: Color get() = accentState.primary
    val Violet: Color get() = accentState.secondary
    val Cyan = Color(0xFF22D3EE)
    val Pink = Color(0xFFF472B6)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF93A3BA)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
}

private fun sonicColorScheme(accent: AccentTheme) = darkColorScheme(
    primary = accent.primary,
    onPrimary = Color(0xFF04121C),
    primaryContainer = Color(0xFF0C3350),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = accent.secondary,
    onSecondary = Color(0xFF0B1020),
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
    surfaceContainerLow = Color(0xFF0B101C),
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
    val accent = SonicColors.accent
    MaterialTheme(
        colorScheme = sonicColorScheme(accent),
        typography = SonicTypography,
        content = content,
    )
}
