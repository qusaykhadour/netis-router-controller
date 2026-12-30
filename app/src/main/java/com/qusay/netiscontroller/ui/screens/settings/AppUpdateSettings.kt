package com.qusay.netiscontroller.ui.screens.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.internet.AppUpdates
import com.qusay.netiscontroller.data.internet.PublicRelease
import com.qusay.netiscontroller.data.internet.UpdateCheck
import com.qusay.netiscontroller.platform.appReleaseBrowserIntent
import com.qusay.netiscontroller.platform.hasUpdateNotificationPermission
import com.qusay.netiscontroller.ui.components.pulseGlassSurface
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class ManualUpdateState(val checking: Boolean = false, val result: UpdateCheck? = null)

@HiltViewModel
internal class AppUpdateViewModel @Inject constructor(private val updates: AppUpdates) : ViewModel() {
    val release = updates.release
    private val mutableManual = MutableStateFlow(ManualUpdateState())
    val manual = mutableManual.asStateFlow()

    suspend fun checkOnOpen() { updates.check() }

    fun checkNow() {
        if (mutableManual.value.checking) return
        mutableManual.value = ManualUpdateState(checking = true)
        viewModelScope.launch {
            try {
                mutableManual.value = ManualUpdateState(result = updates.check(manual = true))
            } finally {
                if (mutableManual.value.checking) mutableManual.value = ManualUpdateState()
            }
        }
    }

    fun notificationsAllowed() { viewModelScope.launch { updates.notifyIfAllowed() } }
}

@Composable
internal fun AppUpdateSettings(viewModel: AppUpdateViewModel) {
    val manual by viewModel.manual.collectAsStateWithLifecycle()
    val release by viewModel.release.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider()
        OutlinedButton(onClick = viewModel::checkNow, enabled = !manual.checking, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (manual.checking) R.string.app_update_checking else R.string.app_update_check))
        }
        val feedback = when (manual.result) {
            UpdateCheck.Current -> R.string.app_update_current.takeIf { release == null }
            UpdateCheck.Failed -> R.string.app_update_failed
            else -> null
        }
        if (feedback != null) Text(stringResource(feedback), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (manual.result == UpdateCheck.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall)
        release?.let { AvailableRelease(it) }
        UpdateNotificationPermission(viewModel::notificationsAllowed)
    }
}

@Composable
private fun AvailableRelease(release: PublicRelease) {
    val context = LocalContext.current
    var expanded by rememberSaveable(release.tag) { mutableStateOf(false) }
    var browserFailed by rememberSaveable(release.tag) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().pulseGlassSurface(14.dp).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.app_update_available, release.tag),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.app_update_notes), style = MaterialTheme.typography.labelLarge)
        Text(release.notes.ifBlank { stringResource(R.string.app_update_no_notes) },
            style = MaterialTheme.typography.bodySmall, maxLines = if (expanded) Int.MAX_VALUE else 6,
            overflow = TextOverflow.Ellipsis)
        if (release.notes.length > 180 || release.notes.count { it == '\n' } >= 6) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(stringResource(if (expanded) R.string.app_update_less_notes else R.string.app_update_more_notes))
            }
        }
        Button(onClick = {
            browserFailed = try {
                context.startActivity(appReleaseBrowserIntent(release))
                false
            } catch (_: ActivityNotFoundException) { true }
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.app_update_open_release)) }
        if (browserFailed) Text(stringResource(R.string.developer_browser_unavailable),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun UpdateNotificationPermission(onGranted: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(hasUpdateNotificationPermission(context)) }
    DisposableEffect(context, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = hasUpdateNotificationPermission(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        if (allowed) onGranted()
    }
    if (!granted) {
        Text(stringResource(R.string.app_update_permission_explanation),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
            Text(stringResource(R.string.app_update_permission_action))
        }
    }
}
