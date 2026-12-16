package com.movra.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B7A53),
    onPrimary = Color.White,
    background = Color(0xFFF1F2EC),
    onBackground = Color(0xFF10171C),
    surface = Color(0xFFFAFBF7),
    onSurface = Color(0xFF10171C)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF56D6A5),
    onPrimary = Color(0xFF08231A),
    background = Color(0xFF0E1418),
    onBackground = Color(0xFFF2EFE5),
    surface = Color(0xFF161F24),
    onSurface = Color(0xFFF2EFE5)
)

@Composable
fun MovraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
