package com.movra.android.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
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

// X.com Mobile App ("Lights Out" True Black): pure OLED black canvas, crisp hairline dividers, X Blue accent.
private val DarkColors = darkColorScheme(
    primary = Color(0xFFEFF3F4),
    onPrimary = Color(0xFF0F1419),
    primaryContainer = Color(0xFF202327),
    onPrimaryContainer = Color(0xFFE7E9EA),
    inversePrimary = Color(0xFF0F1419),
    secondary = Color(0xFF71767B),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF202327),
    onSecondaryContainer = Color(0xFFE7E9EA),
    tertiary = Color(0xFF1D9BF0),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF0C2B42),
    onTertiaryContainer = Color(0xFF8ED0F9),
    background = Color(0xFF000000),
    onBackground = Color(0xFFE7E9EA),
    surface = Color(0xFF16181C),
    onSurface = Color(0xFFE7E9EA),
    surfaceVariant = Color(0xFF202327),
    onSurfaceVariant = Color(0xFF71767B),
    surfaceTint = Color(0xFF1D9BF0),
    inverseSurface = Color(0xFFEFF3F4),
    inverseOnSurface = Color(0xFF0F1419),
    error = Color(0xFFF4212E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF330C10),
    onErrorContainer = Color(0xFFFFB3B8),
    outline = Color(0xFF3E4144),
    outlineVariant = Color(0xFF2F3336),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF202327),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0F1114),
    surfaceContainer = Color(0xFF16181C),
    surfaceContainerHigh = Color(0xFF1D1F23),
    surfaceContainerHighest = Color(0xFF202327),
)

private val Sans = FontFamily.SansSerif

private fun style(
    size: Int,
    line: Int,
    weight: FontWeight,
    tracking: Double = 0.0,
    fontFeatureSettings: String? = null,
) = TextStyle(
    fontFamily = Sans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = fontFeatureSettings,
)

private val MovraTypography = Typography(
    displayLarge = style(48, 56, FontWeight.Normal, -1.2),
    displayMedium = style(42, 50, FontWeight.Normal, -1.0),
    displaySmall = style(36, 44, FontWeight.Normal, -0.8),
    headlineLarge = style(32, 40, FontWeight.Medium, -0.6),
    headlineMedium = style(28, 36, FontWeight.Medium, -0.45),
    headlineSmall = style(24, 32, FontWeight.Medium, -0.35),
    titleLarge = style(20, 28, FontWeight.SemiBold, -0.25),
    titleMedium = style(16, 24, FontWeight.SemiBold, -0.15),
    titleSmall = style(14, 20, FontWeight.Medium, -0.05),
    bodyLarge = style(16, 24, FontWeight.Normal, 0.05),
    bodyMedium = style(14, 21, FontWeight.Normal, 0.1),
    bodySmall = style(13, 19, FontWeight.Normal, 0.15),
    labelLarge = style(14, 20, FontWeight.Medium, 0.15, fontFeatureSettings = "tnum"),
    labelMedium = style(12, 16, FontWeight.Medium, 0.25, fontFeatureSettings = "tnum"),
    labelSmall = style(11, 16, FontWeight.Medium, 0.35, fontFeatureSettings = "tnum"),
)

private val MovraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun MovraTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }
    MaterialTheme(
        colorScheme = DarkColors,
        typography = MovraTypography,
        shapes = MovraShapes,
        content = content
    )
}
