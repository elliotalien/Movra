package com.movra.android.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

// Paper light: warm neutral stock, ink type, one signal green.
private val LightColors = lightColorScheme(
    primary = Color(0xFF161A18),
    onPrimary = Color(0xFFFBFAF6),
    primaryContainer = Color(0xFFE3E5E0),
    onPrimaryContainer = Color(0xFF1B1F1C),
    inversePrimary = Color(0xFFC6CBC5),
    secondary = Color(0xFF4D534E),
    onSecondary = Color(0xFFFBFAF6),
    secondaryContainer = Color(0xFFE7E7E1),
    onSecondaryContainer = Color(0xFF1C201D),
    tertiary = Color(0xFF0B7A53),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD7EFE4),
    onTertiaryContainer = Color(0xFF063E2B),
    background = Color(0xFFF3F1EB),
    onBackground = Color(0xFF171A18),
    surface = Color(0xFFF9F8F4),
    onSurface = Color(0xFF171A18),
    surfaceVariant = Color(0xFFEAE7DF),
    onSurfaceVariant = Color(0xFF636861),
    surfaceTint = Color(0xFF161A18),
    inverseSurface = Color(0xFF171A18),
    inverseOnSurface = Color(0xFFF3F1EB),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF8E3DF),
    onErrorContainer = Color(0xFF5A1612),
    outline = Color(0xFFB9B6AD),
    outlineVariant = Color(0xFFE0DDD4),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFBFAF6),
    surfaceDim = Color(0xFFE7E4DD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF9F8F4),
    surfaceContainer = Color(0xFFF3F1EB),
    surfaceContainerHigh = Color(0xFFEDEBE4),
    surfaceContainerHighest = Color(0xFFE7E4DD),
)

// Ink dark: near-black with a green cast, warm paper type.
private val DarkColors = darkColorScheme(
    primary = Color(0xFFECEAE3),
    onPrimary = Color(0xFF141816),
    primaryContainer = Color(0xFF262C29),
    onPrimaryContainer = Color(0xFFF0EEE7),
    inversePrimary = Color(0xFF161A18),
    secondary = Color(0xFFC1C7C1),
    onSecondary = Color(0xFF1D221F),
    secondaryContainer = Color(0xFF272E2A),
    onSecondaryContainer = Color(0xFFE2E5E0),
    tertiary = Color(0xFF56D6A5),
    onTertiary = Color(0xFF06281D),
    tertiaryContainer = Color(0xFF123C2E),
    onTertiaryContainer = Color(0xFFB7EED8),
    background = Color(0xFF0D1110),
    onBackground = Color(0xFFEDEBE4),
    surface = Color(0xFF141A17),
    onSurface = Color(0xFFEDEBE4),
    surfaceVariant = Color(0xFF232B27),
    onSurfaceVariant = Color(0xFFA8AFA9),
    surfaceTint = Color(0xFFECEAE3),
    inverseSurface = Color(0xFFEDEBE4),
    inverseOnSurface = Color(0xFF141816),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF3A1A17),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF525A55),
    outlineVariant = Color(0xFF2A322E),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF1D2420),
    surfaceDim = Color(0xFF0D1110),
    surfaceContainerLowest = Color(0xFF0D1110),
    surfaceContainerLow = Color(0xFF121815),
    surfaceContainer = Color(0xFF161C19),
    surfaceContainerHigh = Color(0xFF1B221F),
    surfaceContainerHighest = Color(0xFF202824),
)

private val Sans = FontFamily.SansSerif

private fun style(
    size: Int,
    line: Int,
    weight: FontWeight,
    tracking: Double = 0.0,
) = TextStyle(
    fontFamily = Sans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
)

private val MovraTypography = Typography(
    displayLarge = style(48, 56, FontWeight.Normal, -1.0),
    displayMedium = style(42, 50, FontWeight.Normal, -0.9),
    displaySmall = style(36, 44, FontWeight.Normal, -0.7),
    headlineLarge = style(32, 40, FontWeight.Medium, -0.5),
    headlineMedium = style(28, 36, FontWeight.Medium, -0.4),
    headlineSmall = style(24, 32, FontWeight.Medium, -0.3),
    titleLarge = style(20, 28, FontWeight.SemiBold, -0.2),
    titleMedium = style(16, 24, FontWeight.SemiBold, -0.1),
    titleSmall = style(14, 20, FontWeight.Medium, 0.0),
    bodyLarge = style(16, 24, FontWeight.Normal, 0.1),
    bodyMedium = style(14, 21, FontWeight.Normal, 0.1),
    bodySmall = style(13, 19, FontWeight.Normal, 0.15),
    labelLarge = style(14, 20, FontWeight.Medium, 0.2),
    labelMedium = style(12, 16, FontWeight.Medium, 0.3),
    labelSmall = style(11, 16, FontWeight.Medium, 0.4),
)

private val MovraShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun MovraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MovraTypography,
        shapes = MovraShapes,
        content = content
    )
}
