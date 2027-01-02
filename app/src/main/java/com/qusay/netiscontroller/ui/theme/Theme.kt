package com.qusay.netiscontroller.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val DayScheme = lightColorScheme(
    primary = Color(0xFF006D9E), onPrimary = Color.White,
    primaryContainer = Color(0xFFCBEAFF), onPrimaryContainer = Color(0xFF002E47),
    secondary = Color(0xFF006A70), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCEFF0), onSecondaryContainer = Color(0xFF00363A),
    tertiary = Color(0xFF3E5AA9), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCE4FF), onTertiaryContainer = Color(0xFF0A205C),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF2F8FC), onBackground = Color(0xFF132C3A),
    surface = Color.White, onSurface = Color(0xFF132C3A),
    surfaceVariant = Color(0xFFE4F0F7), onSurfaceVariant = Color(0xFF3D5563),
    surfaceContainer = Color(0xFFEAF4FA), surfaceContainerHigh = Color(0xFFE4F0F7),
    outline = Color(0xFF607A89), outlineVariant = Color(0xFFC2D7E4),
)

private val NightScheme = darkColorScheme(
    primary = PulseBlue, onPrimary = Color(0xFF031C31),
    primaryContainer = Color(0xFF153F57), onPrimaryContainer = Color(0xFFD1EEFF),
    secondary = Color(0xFF87D9DD), onSecondary = Color(0xFF00373B),
    secondaryContainer = Color(0xFF15494D), onSecondaryContainer = Color(0xFFBCF1F2),
    tertiary = Color(0xFFA9C3FF), onTertiary = Color(0xFF0D285F),
    tertiaryContainer = Color(0xFF213C7A), onTertiaryContainer = Color(0xFFDCE4FF),
    error = Color(0xFFFFB4AB), onError = Color(0xFF5C0A08),
    errorContainer = Color(0xFF7D1D1A), onErrorContainer = Color(0xFFFFDAD6),
    background = NightBackground, onBackground = PulseInk,
    surface = PulseSurface, onSurface = PulseInk,
    surfaceVariant = Color(0xFF122338), onSurfaceVariant = Color(0xFFA1B4CA),
    surfaceContainer = PulseSurface, surfaceContainerHigh = Color(0xFF122338),
    outline = Color(0xFF8BA5B6), outlineVariant = PulseEdge,
)

internal fun netisColorScheme(darkTheme: Boolean): ColorScheme = if (darkTheme) NightScheme else DayScheme

private val RouterShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun NetisRouterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isRtl: Boolean = LocalLayoutDirection.current == LayoutDirection.Rtl,
    content: @Composable () -> Unit,
) {
    val typography = remember(isRtl) { netisTypography(isRtl) }
    CompositionLocalProvider(LocalPulseColors provides pulseColors(darkTheme)) {
        MaterialTheme(
            colorScheme = netisColorScheme(darkTheme),
            typography = typography,
            shapes = RouterShapes,
            content = content,
        )
    }
}
