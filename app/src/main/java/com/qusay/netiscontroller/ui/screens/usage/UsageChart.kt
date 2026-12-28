package com.qusay.netiscontroller.ui.screens.usage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.usage.DailyUsage

@Composable
fun UsageChart(daily: List<DailyUsage>, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.usage_chart_description)
    val barColor = MaterialTheme.colorScheme.primary
    val gapColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(
            modifier = modifier
                .fillMaxWidth()
                .height(160.dp)
                .testTag("usage_chart")
                .semantics { contentDescription = description },
        ) {
            if (daily.isEmpty()) return@Canvas
            val count = daily.size
            val slot = size.width / count
            val barWidth = (slot * 0.7f).coerceAtLeast(1f)
            val maxBytes = daily.mapNotNull { it.estimatedBytes }.maxOrNull()?.coerceAtLeast(1L) ?: 1L
            daily.forEachIndexed { index, day ->
                val x = index * slot + (slot - barWidth) / 2f
                val bytes = day.estimatedBytes
                if (bytes != null) {
                    val ratio = (bytes.toDouble() / maxBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
                    val barHeight = (ratio * size.height * 0.85f).coerceAtLeast(2f)
                    drawRect(
                        color = barColor,
                        topLeft = Offset(x, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                    )
                } else {
                    drawRect(
                        color = gapColor,
                        topLeft = Offset(x, size.height - 2f),
                        size = Size(barWidth, 2f),
                    )
                }
            }
        }
    }
}
