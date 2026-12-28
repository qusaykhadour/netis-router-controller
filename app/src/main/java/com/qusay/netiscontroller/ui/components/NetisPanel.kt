package com.qusay.netiscontroller.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Soft, opaque glass-style surface: legible in both themes without a live blur. */
@Composable
internal fun NetisPanel(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    featured: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = color,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.82f)),
        tonalElevation = if (featured) 0.dp else 1.dp,
        shadowElevation = if (featured) 8.dp else 2.dp,
        content = content,
    )
}
