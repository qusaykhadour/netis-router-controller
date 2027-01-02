package com.qusay.netiscontroller.ui.screens

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.internet.CloudflareSpeedTest
import com.qusay.netiscontroller.data.internet.SpeedPhase
import com.qusay.netiscontroller.data.internet.SpeedProgress
import com.qusay.netiscontroller.data.internet.SpeedResult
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
import javax.inject.Inject
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue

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
                val result = withTimeoutOrNull(90_000) { test.measure(::setProgress) }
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
