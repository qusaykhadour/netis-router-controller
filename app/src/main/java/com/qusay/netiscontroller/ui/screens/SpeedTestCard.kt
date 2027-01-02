package com.qusay.netiscontroller.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.internet.SpeedPhase
import com.qusay.netiscontroller.ui.components.PulseHeroCard
import com.qusay.netiscontroller.ui.theme.TabularMetricStyle
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SpeedTestCard(state: SpeedTestState, onToggle: () -> Unit) {
    val progress = state.progress
    val colors = MaterialTheme.colorScheme
    PulseHeroCard {
        Text(stringResource(R.string.speed_test_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.speed_test_provider), style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            val fraction = progress?.let { (it.phase.ordinal + it.fraction) / 3f } ?: 0f
            val sweep = animateFloatAsState(360f * fraction, tween(220), label = "speed test progress")
            Canvas(Modifier.size(112.dp).then(if (progress != null) Modifier.progressSemantics(fraction) else Modifier)) {
                val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                drawArc(colors.outlineVariant, -90f, 360f, false, style = stroke)
                if (progress != null) drawArc(colors.primary, -90f, sweep.value, false, style = stroke)
            }
            Button(onClick = onToggle, modifier = Modifier.size(94.dp), shape = CircleShape,
                contentPadding = PaddingValues(8.dp)) {
                Text(stringResource(if (progress == null) R.string.speed_test_go else R.string.cancel),
                    textAlign = TextAlign.Center)
            }
        }
        val results = state.saved.takeIf { progress == null }?.result
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SpeedMetric(R.string.speed_test_ping, R.string.speed_test_ms_value, results?.pingMs ?: state.ping, Modifier.weight(1f))
            SpeedMetric(R.string.speed_test_download, R.string.speed_test_mbps_value, results?.downloadMbps ?: state.download, Modifier.weight(1f))
            SpeedMetric(R.string.speed_test_upload, R.string.speed_test_mbps_value, results?.uploadMbps ?: state.upload, Modifier.weight(1f))
        }
        val runningStatus = when (progress?.phase) {
            SpeedPhase.Ping -> stringResource(R.string.speed_test_testing_ping)
            SpeedPhase.Download -> stringResource(R.string.speed_test_testing_download)
            SpeedPhase.Upload -> stringResource(R.string.speed_test_testing_upload)
            null -> null
        }
        if (runningStatus != null) {
            SpeedCaption(runningStatus)
        } else {
            if (state.failed) SpeedCaption(stringResource(R.string.speed_test_failed), error = true)
            state.saved?.let {
                val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT,
                    LocalConfiguration.current.locales[0]).format(Date(it.time))
                SpeedCaption(stringResource(R.string.speed_test_last_result, date))
            }
            SpeedCaption(stringResource(R.string.speed_test_data_use))
        }
    }
}

@Composable
private fun SpeedCaption(text: String, error: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Text(text, Modifier.padding(top = 8.dp), color = if (error) colors.error else colors.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun SpeedMetric(label: Int, format: Int, reading: Double?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        Text(reading?.let { stringResource(format, it) } ?: stringResource(R.string.speed_test_no_value),
            style = TabularMetricStyle, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
    }
}
