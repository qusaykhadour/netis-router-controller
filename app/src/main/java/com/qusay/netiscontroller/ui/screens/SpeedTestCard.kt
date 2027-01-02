package com.qusay.netiscontroller.ui.screens

import android.content.Context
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.internet.CloudflareSpeedTest
import com.qusay.netiscontroller.data.internet.SpeedPhase
import com.qusay.netiscontroller.data.internet.SpeedProgress
import com.qusay.netiscontroller.data.internet.SpeedResult
import com.qusay.netiscontroller.ui.components.PulseHeroCard
import com.qusay.netiscontroller.ui.theme.TabularMetricStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

internal data class SavedSpeed(val result: SpeedResult, val time: Long)

internal data class SpeedTestState(
    val saved: SavedSpeed? = null,
    val progress: SpeedProgress? = null,
    val ping: Double? = null,
    val download: Double? = null,
    val upload: Double? = null,
    val failed: Boolean = false,
)

@HiltViewModel
internal class SpeedTestViewModel @Inject constructor(
    private val test: CloudflareSpeedTest,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SpeedTestState())
    val state = mutableState.asStateFlow()
    private val prefs by lazy { context.getSharedPreferences("measured_internet_speed", Context.MODE_PRIVATE) }
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { load() }
            if (saved != null) mutableState.update { if (it.saved == null) it.copy(saved = saved) else it }
        }
    }

    fun toggle() {
        if (job?.isCompleted == false) {
            cancel()
            return
        }
        job = viewModelScope.launch {
            mutableState.update { SpeedTestState(saved = it.saved, progress = SpeedProgress(SpeedPhase.Ping)) }
            try {
                val result = withTimeoutOrNull(60_000) { test.measure(::setProgress) }
                    ?: throw IOException("Speed test timed out")
                val saved = SavedSpeed(result, System.currentTimeMillis())
                withContext(Dispatchers.IO) { persist(saved) }
                mutableState.value = SpeedTestState(saved = saved)
            } catch (_: IOException) {
                mutableState.update { SpeedTestState(saved = it.saved, failed = true) }
            } finally {
                mutableState.update { if (it.progress == null) it else SpeedTestState(saved = it.saved) }
            }
        }
    }

    fun cancel() { job?.cancel() }

    private fun setProgress(value: SpeedProgress) {
        mutableState.update {
            val next = it.copy(progress = value)
            when (value.phase) {
                SpeedPhase.Ping -> next.copy(ping = value.reading)
                SpeedPhase.Download -> next.copy(download = value.reading)
                SpeedPhase.Upload -> next.copy(upload = value.reading)
            }
        }
    }

    private fun load(): SavedSpeed? {
        val time = prefs.getLong("when", 0L)
        val readings = listOf("ping", "download", "upload").map { Double.fromBits(prefs.getLong(it, 0L)) }
        if (time <= 0 || readings.any { !it.isFinite() || it <= 0 }) return null
        return SavedSpeed(SpeedResult(readings[0], readings[1], readings[2]), time)
    }

    private fun persist(saved: SavedSpeed) {
        prefs.edit().putLong("when", saved.time)
            .putLong("ping", saved.result.pingMs.toRawBits())
            .putLong("download", saved.result.downloadMbps.toRawBits())
            .putLong("upload", saved.result.uploadMbps.toRawBits()).apply()
    }
}

@Composable
internal fun SpeedTestRoute(viewModel: SpeedTestViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(viewModel, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.cancel()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            viewModel.cancel()
        }
    }
    SpeedTestCard(state, viewModel::toggle)
}

@Composable
private fun SpeedTestCard(state: SpeedTestState, onToggle: () -> Unit) {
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
