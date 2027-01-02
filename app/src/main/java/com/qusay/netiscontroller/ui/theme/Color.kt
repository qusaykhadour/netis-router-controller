package com.qusay.netiscontroller.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class PulseColors(
    val isDark: Boolean,
    val success: Color,
    val warning: Color,
    val caution: Color,
    val glassEdge: Color,
    val glassTint: Color,
)

internal val NightBackground = Color(0xFF070F1B)
internal val PulseInk = Color(0xFFF3F9FF)
internal val PulseSurface = Color(0xFF111E2F)
internal val PulseBlue = Color(0xFF66D8FF)
internal val PulseEdge = Color(0x20B2D5FF)
internal val PulseTint = Color(0x1653CFFF)

// Darken semantic accents in light mode so small status labels stay above 4.5:1 contrast.
private val DayPulseColors = PulseColors(
    isDark = false,
    success = Color(0xFF006B52),
    warning = Color(0xFF874500),
    caution = Color(0xFF765500),
    glassEdge = Color(0xFFC2D7E4),
    glassTint = Color(0xFFCBEAFF),
)

private val NightPulseColors = PulseColors(
    isDark = true,
    success = Color(0xFF51E5B7),
    warning = Color(0xFFFFC487),
    caution = Color(0xFFF8D879),
    glassEdge = PulseEdge,
    glassTint = PulseTint,
)

internal fun pulseColors(darkTheme: Boolean): PulseColors = if (darkTheme) NightPulseColors else DayPulseColors

val LocalPulseColors = staticCompositionLocalOf { DayPulseColors }

val successAccent: Color
    @Composable get() = LocalPulseColors.current.success

val warningAccent: Color
    @Composable get() = LocalPulseColors.current.warning

internal val latencyCautionAccent: Color
    @Composable get() = LocalPulseColors.current.caution
