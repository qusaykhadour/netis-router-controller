package com.mahfazati.netiscontroller.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = YellowHighlight,
    onPrimary = DarkTealDark,
    primaryContainer = YellowDark,
    onPrimaryContainer = DarkTealDark,
    secondary = DarkTealLight,
    onSecondary = TextPrimary,
    secondaryContainer = DarkTeal,
    onSecondaryContainer = TextPrimary,
    tertiary = YellowLight,
    onTertiary = DarkTealDark,
    background = SurfaceDark,
    onBackground = TextPrimary,
    surface = SurfaceDarkVariant,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    error = ErrorRed,
    onError = Color.White,
    outline = TextTertiary
)

@Composable
fun NetisRouterTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}
