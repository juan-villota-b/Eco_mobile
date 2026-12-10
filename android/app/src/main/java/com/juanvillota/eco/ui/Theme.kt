package com.juanvillota.eco.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Shared spacing and minimum sizes for the hidden "Avanzado" screen. The
 * "Ahora" screen has its own system in [NowDimens]; keeping this object intact
 * means the advanced screen does not move when the main screen changes.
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
 * Raw "intaglio" tokens from the design spec. Paper and ink first: the dark
 * palette is canonical. Amber is money and voice, mint is the sensor, coral is
 * a broken instrument. Nothing else is allowed to be loud.
 */
@Immutable
data class EcoPalette(
    val isDark: Boolean,
    val ink1000: Color,
    val ink900: Color,
    val ink800: Color,
    val ink700: Color,
    val hairline: Color,
    val border: Color,
    val paper: Color,
    val paperDim: Color,
    val paperMute: Color,
    val amber: Color,
    val amberDeep: Color,
    val onAmber: Color,
    val mint: Color,
    val mintSurface: Color,
    val danger: Color,
    val dangerSurface: Color,
    val person: Color,
    val personBorder: Color,
    val chipScrim: Color,
    val trackVision: Color,
)

internal val EcoDarkPalette = EcoPalette(
    isDark = true,
    ink1000 = Color(0xFF070907),
    ink900 = Color(0xFF0E110F),
    ink800 = Color(0xFF151A17),
    ink700 = Color(0xFF1E2420),
    hairline = Color(0xFF232A25),
    border = Color(0xFF49524A),
    paper = Color(0xFFF3F1E7),
    paperDim = Color(0xFFBDBBAE),
    paperMute = Color(0xFF8F8D80),
    amber = Color(0xFFF5B544),
    amberDeep = Color(0xFFB07E2A),
    onAmber = Color(0xFF1A1205),
    mint = Color(0xFF63DDBC),
    mintSurface = Color(0xFF0F1916),
    danger = Color(0xFFFF8F80),
    dangerSurface = Color(0xFF1E1714),
    person = Color(0xFF1E1C13),
    personBorder = Color(0xFF3A2E17),
    chipScrim = Color(0xFF070907),
    trackVision = Color(0xFF26302B),
)

internal val EcoLightPalette = EcoPalette(
    isDark = false,
    ink1000 = Color(0xFFF5F2E7),
    ink900 = Color(0xFFFFFFFF),
    ink800 = Color(0xFFEFEBDE),
    ink700 = Color(0xFFE4E0D1),
    hairline = Color(0xFFD9D4C4),
    border = Color(0xFF7E7C6C),
    paper = Color(0xFF15160F),
    paperDim = Color(0xFF45463C),
    paperMute = Color(0xFF5B5D4F),
    amber = Color(0xFF8A5A00),
    amberDeep = Color(0xFF6B4500),
    onAmber = Color(0xFFFFFFFF),
    mint = Color(0xFF006B5D),
    mintSurface = Color(0xFFE2F0E9),
    danger = Color(0xFFA4161A),
    dangerSurface = Color(0xFFFBE0DE),
    person = Color(0xFFF0E7D2),
    personBorder = Color(0xFFD8C79E),
    chipScrim = Color(0xFFF5F2E7),
    trackVision = Color(0xFFC9D8D1),
)

val LocalEcoPalette = staticCompositionLocalOf { EcoDarkPalette }

/** The active token set. Use inside composition: `EcoColors.paper`. */
val EcoColors: EcoPalette
    @Composable @ReadOnlyComposable get() = LocalEcoPalette.current

private val EcoDarkScheme = darkColorScheme(
    primary = EcoDarkPalette.amber,
    onPrimary = EcoDarkPalette.onAmber,
    primaryContainer = Color(0xFF3A2A0C),
    onPrimaryContainer = Color(0xFFFFE2A8),
    secondary = EcoDarkPalette.mint,
    onSecondary = Color(0xFF04231B),
    secondaryContainer = Color(0xFF10332A),
    onSecondaryContainer = Color(0xFFC9F7E9),
    tertiary = Color(0xFFCFC9B4),
    onTertiary = Color(0xFF1A1B12),
    background = EcoDarkPalette.ink1000,
    onBackground = EcoDarkPalette.paper,
    surface = EcoDarkPalette.ink900,
    onSurface = EcoDarkPalette.paper,
    surfaceVariant = EcoDarkPalette.ink800,
    onSurfaceVariant = EcoDarkPalette.paperDim,
    surfaceContainerLowest = Color(0xFF050706),
    surfaceContainerLow = EcoDarkPalette.ink900,
    surfaceContainer = Color(0xFF121714),
    surfaceContainerHigh = EcoDarkPalette.ink800,
    surfaceContainerHighest = EcoDarkPalette.ink700,
    outline = EcoDarkPalette.border,
    outlineVariant = EcoDarkPalette.hairline,
    error = EcoDarkPalette.danger,
    onError = Color(0xFF3B0A05),
    errorContainer = EcoDarkPalette.dangerSurface,
    onErrorContainer = Color(0xFFFFDAD4),
    inverseSurface = EcoDarkPalette.paper,
    inverseOnSurface = Color(0xFF11130F),
    inversePrimary = EcoDarkPalette.amberDeep,
    scrim = Color.Black,
)

private val EcoLightScheme = lightColorScheme(
    primary = EcoLightPalette.amber,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE2A8),
    onPrimaryContainer = Color(0xFF2B1B00),
    secondary = EcoLightPalette.mint,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB8F5E5),
    onSecondaryContainer = Color(0xFF00201A),
    tertiary = Color(0xFF5B5D4F),
    onTertiary = Color.White,
    background = EcoLightPalette.ink1000,
    onBackground = EcoLightPalette.paper,
    surface = EcoLightPalette.ink900,
    onSurface = EcoLightPalette.paper,
    surfaceVariant = EcoLightPalette.ink800,
    onSurfaceVariant = EcoLightPalette.paperDim,
    outline = EcoLightPalette.border,
    outlineVariant = EcoLightPalette.hairline,
    error = EcoLightPalette.danger,
    onError = Color.White,
    errorContainer = EcoLightPalette.dangerSurface,
    onErrorContainer = Color(0xFF3D0503),
    inverseSurface = EcoLightPalette.paper,
    inverseOnSurface = Color(0xFFF5F2E7),
    inversePrimary = Color(0xFFF5B544),
    scrim = Color.Black,
)

/**
 * Type scale before the user text scale. The largest style on the main screen
 * is 34 sp and it is a number, not prose.
 */
private fun ecoTypography(textScale: Float): Typography {
    val s = textScale.coerceIn(0.85f, 1.5f)
    fun t(size: Int, lineHeight: Float, weight: FontWeight, tracking: Float, family: FontFamily) =
        TextStyle(
            fontSize = (size * s).sp,
            lineHeight = (lineHeight * s).sp,
            fontWeight = weight,
            letterSpacing = tracking.sp,
            fontFamily = family,
            fontFeatureSettings = if (family == FontFamily.Serif) "tnum" else null,
        )
    return Typography(
        displayLarge = t(34, 40f, FontWeight.SemiBold, -0.5f, FontFamily.Serif),
        displayMedium = t(30, 36f, FontWeight.SemiBold, -0.4f, FontFamily.Serif),
        displaySmall = t(24, 30f, FontWeight.SemiBold, -0.3f, FontFamily.Serif),
        headlineLarge = t(24, 30f, FontWeight.SemiBold, -0.2f, FontFamily.SansSerif),
        headlineMedium = t(20, 26f, FontWeight.SemiBold, -0.1f, FontFamily.SansSerif),
        headlineSmall = t(18, 24f, FontWeight.SemiBold, 0f, FontFamily.SansSerif),
        titleLarge = t(17, 22f, FontWeight.SemiBold, 0f, FontFamily.SansSerif),
        titleMedium = t(15, 20f, FontWeight.SemiBold, 0.1f, FontFamily.SansSerif),
        titleSmall = t(14, 18f, FontWeight.SemiBold, 0.1f, FontFamily.SansSerif),
        bodyLarge = t(16, 23f, FontWeight.Normal, 0.15f, FontFamily.SansSerif),
        bodyMedium = t(15, 21f, FontWeight.Normal, 0.1f, FontFamily.SansSerif),
        bodySmall = t(13, 18f, FontWeight.Normal, 0.2f, FontFamily.SansSerif),
        labelLarge = t(14, 18f, FontWeight.SemiBold, 0.3f, FontFamily.SansSerif),
        labelMedium = t(12, 16f, FontWeight.SemiBold, 0.4f, FontFamily.SansSerif),
        labelSmall = t(11, 14f, FontWeight.SemiBold, 0.8f, FontFamily.SansSerif),
    )
}

/** Extra styles that are not Material slots, all following the same scale. */
@Immutable
data class EcoTypeTokens(
    val wordmark: TextStyle,
    val localLabel: TextStyle,
    val amountInline: TextStyle,
    val amountVision: TextStyle,
    val amountReadout: TextStyle,
    val countTotal: TextStyle,
    val mono: TextStyle,
    val monoSmall: TextStyle,
    val bodyTight: TextStyle,
    val readoutAmount: TextStyle,
    val stateWord: TextStyle,
)

private fun ecoTypeTokens(textScale: Float): EcoTypeTokens {
    val s = textScale.coerceIn(0.85f, 1.5f)
    fun serif(size: Int, lineHeight: Float, weight: FontWeight = FontWeight.SemiBold) = TextStyle(
        fontSize = (size * s).sp,
        lineHeight = (lineHeight * s).sp,
        fontWeight = weight,
        letterSpacing = 0.sp,
        fontFamily = FontFamily.Serif,
        fontFeatureSettings = "tnum",
    )
    return EcoTypeTokens(
        wordmark = TextStyle(
            fontSize = (22 * s).sp,
            lineHeight = (26 * s).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            fontFamily = FontFamily.SansSerif,
        ),
        localLabel = TextStyle(
            fontSize = (9 * s).sp,
            lineHeight = (11 * s).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp,
            fontFamily = FontFamily.SansSerif,
        ),
        amountInline = serif(16, 22f),
        amountVision = serif(16, 20f),
        amountReadout = serif(15, 20f),
        countTotal = serif(34, 40f).copy(letterSpacing = (-0.5f).sp),
        mono = TextStyle(
            fontSize = (11 * s).sp,
            lineHeight = (14 * s).sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
        ),
        monoSmall = TextStyle(
            fontSize = (10 * s).sp,
            lineHeight = (12 * s).sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
        ),
        bodyTight = TextStyle(
            fontSize = (13 * s).sp,
            lineHeight = (17 * s).sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.1.sp,
            fontFamily = FontFamily.SansSerif,
        ),
        readoutAmount = serif(15, 20f),
        stateWord = TextStyle(
            fontSize = (12 * s).sp,
            lineHeight = (16 * s).sp,
            fontWeight = FontWeight.Normal,
            fontFamily = FontFamily.SansSerif,
        ),
    )
}

/** Fluid living type tokens. Use inside composition: `EcoType.amountInline`. */
val EcoType: EcoTypeTokens
    @Composable @ReadOnlyComposable get() = LocalEcoType.current

val LocalEcoType = staticCompositionLocalOf { ecoTypeTokens(1f) }

/**
 * Named motion durations. [reduce] comes from the system animator duration
 * scale; when reduced every animated duration collapses to zero and loops are
 * gated explicitly by their call sites.
 */
@Immutable
data class EcoMotion(val reduce: Boolean = false) {
    fun millis(base: Int): Int = if (reduce) 0 else base
    val pressScale: Float = if (reduce) 1f else 0.97f
}

val LocalEcoMotion = staticCompositionLocalOf { EcoMotion() }

val EcoMotionTokens: EcoMotion
    @Composable @ReadOnlyComposable get() = LocalEcoMotion.current

private fun animatorScaleIsZero(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
} catch (_: Throwable) {
    false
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
    val palette = if (darkTheme) EcoDarkPalette else EcoLightPalette
    val colorScheme = if (darkTheme) EcoDarkScheme else EcoLightScheme
    val typography = remember(textScale) { ecoTypography(textScale) }
    val type = remember(textScale) { ecoTypeTokens(textScale) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var reduceMotion by remember { mutableStateOf(animatorScaleIsZero(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reduceMotion = animatorScaleIsZero(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val motion = remember(reduceMotion) { EcoMotion(reduce = reduceMotion) }

    CompositionLocalProvider(
        LocalEcoPalette provides palette,
        LocalEcoType provides type,
        LocalEcoMotion provides motion,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
