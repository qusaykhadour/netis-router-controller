package com.qusay.netiscontroller.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = YellowHighlight,
    onPrimary = Color(0xFF392D07),
    primaryContainer = Color(0xFF564415),
    onPrimaryContainer = Color(0xFFFFE5A0),
    secondary = Color(0xFF86D9D0),
    onSecondary = Color(0xFF003734),
    secondaryContainer = Color(0xFF174744),
    onSecondaryContainer = Color(0xFFB8F4ED),
    tertiary = Color(0xFFA6CCFF),
    background = SurfaceDark,
    onBackground = TextPrimary,
    surface = SurfaceDarkVariant,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    error = ErrorRed,
    onError = Color(0xFF690005),
    outline = Color(0xFF82999E),
    outlineVariant = Color(0xFF31464D),
)

private val RouterShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun NetisRouterTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColorScheme, typography = Typography, shapes = RouterShapes, content = content)
}
