package com.qusay.netiscontroller.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Darken the semantic accents in light mode so small status labels stay legible.
val successAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.background == NightBackground) Color(0xFF79DFBF) else Color(0xFF006B52)

val warningAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.background == NightBackground) Color(0xFFFFC487) else Color(0xFF874500)

internal val latencyCautionAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.background == NightBackground) Color(0xFFF8D879) else Color(0xFF765500)

internal val NightBackground = Color(0xFF0D1D2A)
