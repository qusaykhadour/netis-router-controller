package com.qusay.netiscontroller.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DayScheme = lightColorScheme(
    primary = Color(0xFF006D9E), onPrimary = Color.White,
    primaryContainer = Color(0xFFCBEAFF), onPrimaryContainer = Color(0xFF002E47),
    secondary = Color(0xFF006A70), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCEFF0), onSecondaryContainer = Color(0xFF00363A),
    background = Color(0xFFF2F8FC), onBackground = Color(0xFF132C3A),
    surface = Color.White, onSurface = Color(0xFF132C3A),
    surfaceVariant = Color(0xFFE4F0F7), onSurfaceVariant = Color(0xFF3D5563),
    surfaceContainer = Color(0xFFEAF4FA), surfaceContainerHigh = Color(0xFFE4F0F7),
    outline = Color(0xFF607A89), outlineVariant = Color(0xFFC2D7E4),
)

private val NightScheme = darkColorScheme(
    primary = Color(0xFF82D2FF), onPrimary = Color(0xFF00344E),
    primaryContainer = Color(0xFF153F57), onPrimaryContainer = Color(0xFFD1EEFF),
    secondary = Color(0xFF87D9DD), onSecondary = Color(0xFF00373B),
    secondaryContainer = Color(0xFF15494D), onSecondaryContainer = Color(0xFFBCF1F2),
    background = NightBackground, onBackground = Color(0xFFEDF6FC),
    surface = Color(0xFF162A3A), onSurface = Color(0xFFEDF6FC),
    surfaceVariant = Color(0xFF1E3547), onSurfaceVariant = Color(0xFFB7CAD6),
    surfaceContainer = Color(0xFF162A3A), surfaceContainerHigh = Color(0xFF1E3547),
    outline = Color(0xFF8BA5B6), outlineVariant = Color(0xFF3E5869),
)

internal fun netisColorScheme(darkTheme: Boolean): ColorScheme = if (darkTheme) NightScheme else DayScheme

private val RouterShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun NetisRouterTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = netisColorScheme(darkTheme),
        typography = Typography,
        shapes = RouterShapes,
        content = content,
    )
}
