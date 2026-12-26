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

// Dark Blood: obsidian oxblood stock, warm bone-ivory type, one blood crimson accent.
private val DarkBloodColors = darkColorScheme(
    primary = Color(0xFFF2EAE8),
    onPrimary = Color(0xFF140B0D),
    primaryContainer = Color(0xFF2B1B1F),
    onPrimaryContainer = Color(0xFFF7EFED),
    inversePrimary = Color(0xFF1A0F12),
    secondary = Color(0xFFC9B5B8),
    onSecondary = Color(0xFF1E1215),
    secondaryContainer = Color(0xFF2A191D),
    onSecondaryContainer = Color(0xFFEBDCDD),
    tertiary = Color(0xFFD93848),
    onTertiary = Color(0xFFFFF5F6),
    tertiaryContainer = Color(0xFF3D1219),
    onTertiaryContainer = Color(0xFFFFD6DA),
    background = Color(0xFF0B0708),
    onBackground = Color(0xFFF2EAE8),
    surface = Color(0xFF140D0F),
    onSurface = Color(0xFFF2EAE8),
    surfaceVariant = Color(0xFF24161A),
    onSurfaceVariant = Color(0xFFA89598),
    surfaceTint = Color(0xFFF2EAE8),
    inverseSurface = Color(0xFFF2EAE8),
    inverseOnSurface = Color(0xFF140B0D),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF5C0A11),
    errorContainer = Color(0xFF4A1419),
    onErrorContainer = Color(0xFFFFDAD9),
    outline = Color(0xFF543C41),
    outlineVariant = Color(0xFF2D1D21),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF221519),
    surfaceDim = Color(0xFF0B0708),
    surfaceContainerLowest = Color(0xFF090607),
    surfaceContainerLow = Color(0xFF120B0D),
    surfaceContainer = Color(0xFF170E11),
    surfaceContainerHigh = Color(0xFF1F1317),
    surfaceContainerHighest = Color(0xFF27181C),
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
