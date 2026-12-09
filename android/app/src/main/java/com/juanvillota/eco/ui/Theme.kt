package com.juanvillota.eco.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared spacing and minimum sizes. The "Ahora" screen is designed for
 * low-vision use, so primary controls are far larger than the Material
 * minimum: 180 dp for the talk button and at least 96 dp everywhere else.
 */
object EcoDimens {
    val ScreenPadding: Dp = 20.dp
    val SectionGap: Dp = 28.dp
    val ItemGap: Dp = 12.dp
    val CardCorner: Dp = 18.dp
    val MinTouchTarget: Dp = 96.dp
    val AdvancedTouchTarget: Dp = 56.dp
    val TalkButton: Dp = 180.dp
    val CameraPreviewHeight: Dp = 240.dp
}

/**
 * High-contrast dark palette. The warm amber accent is reserved for the
 * primary action and the current state; everything else stays neutral so the
 * interface never competes with the spoken answer.
 */
private val EcoDarkColors = darkColorScheme(
    primary = Color(0xFFFFC24B),
    onPrimary = Color(0xFF241600),
    primaryContainer = Color(0xFF4D3600),
    onPrimaryContainer = Color(0xFFFFE3A8),
    secondary = Color(0xFF8FE3C9),
    onSecondary = Color(0xFF00281F),
    secondaryContainer = Color(0xFF0E4A3C),
    onSecondaryContainer = Color(0xFFC6F7E8),
    tertiary = Color(0xFFA9C7FF),
    onTertiary = Color(0xFF002B57),
    tertiaryContainer = Color(0xFF12345C),
    onTertiaryContainer = Color(0xFFD6E4FF),
    background = Color(0xFF070A12),
    onBackground = Color(0xFFF7F9FF),
    surface = Color(0xFF0D1424),
    onSurface = Color(0xFFF7F9FF),
    surfaceVariant = Color(0xFF1B2436),
    onSurfaceVariant = Color(0xFFD3DBEA),
    outline = Color(0xFF9AA6BC),
    outlineVariant = Color(0xFF3A4559),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF5C0000),
    errorContainer = Color(0xFF5C0000),
    onErrorContainer = Color(0xFFFFDAD6),
)

/** High-contrast light palette with the same roles and a dark-amber accent. */
private val EcoLightColors = lightColorScheme(
    primary = Color(0xFF8A5A00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE2A8),
    onPrimaryContainer = Color(0xFF2B1B00),
    secondary = Color(0xFF006B5D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB8F5E5),
    onSecondaryContainer = Color(0xFF00201A),
    tertiary = Color(0xFF2A5D9E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD6E4FF),
    onTertiaryContainer = Color(0xFF001B3C),
    background = Color(0xFFFFF9EF),
    onBackground = Color(0xFF11151F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF11151F),
    surfaceVariant = Color(0xFFF0E6D4),
    onSurfaceVariant = Color(0xFF3A4152),
    outline = Color(0xFF5C6470),
    outlineVariant = Color(0xFFB9AF9C),
    error = Color(0xFFA4161A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE0DE),
    onErrorContainer = Color(0xFF3D0503),
)

private fun scaled(size: Int, scale: Float): TextUnit = (size * scale).sp

/**
 * Type scale for the low-vision UI. Base sizes are already well above the
 * Material defaults and the whole scale is multiplied by the user's
 * textScale choice (1.0, 1.15 or 1.3).
 */
private fun ecoTypography(textScale: Float): Typography {
    val scale = textScale.coerceIn(0.85f, 1.5f)
    return Typography(
        displayLarge = TextStyle(
            fontSize = scaled(52, scale),
            lineHeight = scaled(60, scale),
            fontWeight = FontWeight.Bold,
        ),
        displayMedium = TextStyle(
            fontSize = scaled(42, scale),
            lineHeight = scaled(50, scale),
            fontWeight = FontWeight.Bold,
        ),
        displaySmall = TextStyle(
            fontSize = scaled(34, scale),
            lineHeight = scaled(42, scale),
            fontWeight = FontWeight.SemiBold,
        ),
        headlineLarge = TextStyle(
            fontSize = scaled(30, scale),
            lineHeight = scaled(38, scale),
            fontWeight = FontWeight.SemiBold,
        ),
        headlineMedium = TextStyle(
            fontSize = scaled(27, scale),
            lineHeight = scaled(34, scale),
            fontWeight = FontWeight.SemiBold,
        ),
        headlineSmall = TextStyle(
            fontSize = scaled(24, scale),
            lineHeight = scaled(31, scale),
            fontWeight = FontWeight.SemiBold,
        ),
        titleLarge = TextStyle(
            fontSize = scaled(26, scale),
            lineHeight = scaled(33, scale),
            fontWeight = FontWeight.SemiBold,
        ),
        titleMedium = TextStyle(
            fontSize = scaled(22, scale),
            lineHeight = scaled(29, scale),
            fontWeight = FontWeight.Medium,
        ),
        titleSmall = TextStyle(
            fontSize = scaled(20, scale),
            lineHeight = scaled(27, scale),
            fontWeight = FontWeight.Medium,
        ),
        bodyLarge = TextStyle(
            fontSize = scaled(22, scale),
            lineHeight = scaled(31, scale),
        ),
        bodyMedium = TextStyle(
            fontSize = scaled(20, scale),
            lineHeight = scaled(28, scale),
        ),
        bodySmall = TextStyle(
            fontSize = scaled(18, scale),
            lineHeight = scaled(25, scale),
        ),
        labelLarge = TextStyle(
            fontSize = scaled(20, scale),
            lineHeight = scaled(26, scale),
            fontWeight = FontWeight.SemiBold,
        ),
        labelMedium = TextStyle(
            fontSize = scaled(18, scale),
            lineHeight = scaled(24, scale),
            fontWeight = FontWeight.Medium,
        ),
        labelSmall = TextStyle(
            fontSize = scaled(16, scale),
            lineHeight = scaled(22, scale),
            fontWeight = FontWeight.Medium,
        ),
    )
}

/**
 * Eco theme. Keeps the original no-argument contract (`EcoTheme { ... }`)
 * while allowing the app shell to inject the dark/light choice and the text
 * scale stored in settings.
 */
@Composable
fun EcoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    textScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) EcoDarkColors else EcoLightColors
    val typography = remember(textScale) { ecoTypography(textScale) }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content,
    )
}
