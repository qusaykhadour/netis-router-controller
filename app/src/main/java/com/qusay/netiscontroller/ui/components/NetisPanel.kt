package com.qusay.netiscontroller.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import com.qusay.netiscontroller.ui.screens.pulseIn
import com.qusay.netiscontroller.ui.theme.NightBackground
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Keep featured status panels tinted; use the Pulse surface for ordinary content. */
@Composable
internal fun NetisPanel(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    featured: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(21.dp)
    val tint = if (color == colors.surface && colors.background == NightBackground)
        listOf(Color(0xe0152538), Color(0xd6111e2f)) else listOf(color, color.copy(alpha = .89f))
    Surface(
        modifier = modifier.pulseIn(380).clip(shape).background(Brush.linearGradient(tint)),
        shape = shape,
        color = Color.Transparent,
        contentColor = androidx.compose.material3.contentColorFor(color),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.82f)),
        tonalElevation = 0.dp,
        shadowElevation = if (featured) 1.dp else 0.dp,
        content = content,
    )
}
