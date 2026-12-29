package com.qusay.netiscontroller.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Darken the semantic accents in light mode so small status labels stay legible.
val successAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.background == NightBackground) Color(0xFF51E5B7) else Color(0xFF006B52)

val warningAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.background == NightBackground) Color(0xFFFFC487) else Color(0xFF874500)

internal val latencyCautionAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.background == NightBackground) Color(0xFFF8D879) else Color(0xFF765500)

internal val NightBackground = Color(0xFF070F1B)
internal val PulseInk = Color(0xFFF3F9FF)
internal val PulseSurface = Color(0xFF111E2F)
internal val PulseBlue = Color(0xFF66D8FF)
internal val PulseEdge = Color(0x20B2D5FF)
internal val PulseTint = Color(0x1653CFFF)
