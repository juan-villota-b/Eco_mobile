package com.juanvillota.acompana.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val AcompanaColors = darkColorScheme(
    primary = Color(0xFFF3B33D),
    onPrimary = Color(0xFF201400),
    primaryContainer = Color(0xFF4A3508),
    onPrimaryContainer = Color(0xFFFFE7B8),
    secondary = Color(0xFF8FD3C7),
    onSecondary = Color(0xFF00201B),
    background = Color(0xFF0B1020),
    onBackground = Color(0xFFFFF6E5),
    surface = Color(0xFF151C30),
    onSurface = Color(0xFFFFF6E5),
    surfaceVariant = Color(0xFF202942),
    onSurfaceVariant = Color(0xFFB8C0D0),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val AcompanaTypography = Typography(
    displayLarge = TextStyle(fontSize = 48.sp, lineHeight = 54.sp, fontWeight = FontWeight.Bold),
    displayMedium = TextStyle(fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 22.sp, lineHeight = 30.sp),
    bodyMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp),
    bodySmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun AcompanaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AcompanaColors,
        typography = AcompanaTypography,
        content = content,
    )
}
