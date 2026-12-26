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

// Dark Blood × Liquid Glass: obsidian-oxblood canvas, translucent specular glass,
// bone-ivory type, and one luminous blood crimson accent.
private val DarkBloodColors = darkColorScheme(
    primary = Color(0xFFF6EFF0),
    onPrimary = Color(0xFF14080B),
    primaryContainer = Color(0xFF2C171D),
    onPrimaryContainer = Color(0xFFFAF3F4),
    inversePrimary = Color(0xFF180A0E),
    secondary = Color(0xFFCFB8BC),
    onSecondary = Color(0xFF1E1014),
    secondaryContainer = Color(0xFF2B171D),
    onSecondaryContainer = Color(0xFFF0E1E3),
    tertiary = Color(0xFFE03C4E),
    onTertiary = Color(0xFFFFF5F6),
    tertiaryContainer = Color(0xFF3F111A),
    onTertiaryContainer = Color(0xFFFFD6DA),
    background = Color(0xFF080406),
    onBackground = Color(0xFFF6EFF0),
    surface = Color(0xFF140B0E),
    onSurface = Color(0xFFF6EFF0),
    surfaceVariant = Color(0xFF26161B),
    onSurfaceVariant = Color(0xFFB5A3A7),
    surfaceTint = Color(0xFFF6EFF0),
    inverseSurface = Color(0xFFF6EFF0),
    inverseOnSurface = Color(0xFF14080B),
    error = Color(0xFFFF6B73),
    onError = Color(0xFF5C0A13),
    errorContainer = Color(0xFF471219),
    onErrorContainer = Color(0xFFFFDAD9),
    outline = Color(0xFF5C3D45),
    outlineVariant = Color(0xFF362127),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF26161C),
    surfaceDim = Color(0xFF080406),
    surfaceContainerLowest = Color(0xFF060305),
    surfaceContainerLow = Color(0xFF11080B),
    surfaceContainer = Color(0xFF170C10),
    surfaceContainerHigh = Color(0xFF201217),
    surfaceContainerHighest = Color(0xFF29181E),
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
        colorScheme = DarkBloodColors,
        typography = MovraTypography,
        shapes = MovraShapes,
        content = content
    )
}
