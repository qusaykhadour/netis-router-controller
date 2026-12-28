package com.qusay.netiscontroller.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppSettings
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.domain.notifications.parseDailyUsageLimit
import com.qusay.netiscontroller.ui.components.NetisPanel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MonitoringSettingsViewModel @Inject constructor(private val prefs: RouterPreferences) : ViewModel() {
    val settings = prefs.settings

    fun setBackground(enabled: Boolean) { viewModelScope.launch { prefs.setBackgroundMonitoring(enabled) } }
    fun setDeviceAlerts(enabled: Boolean) { viewModelScope.launch { prefs.setNewDeviceNotifications(enabled) } }
    fun setDailyLimit(limit: Int?) { viewModelScope.launch { prefs.setDailyUsageLimitMiB(limit) } }
}

@Composable
internal fun MonitoringSettings(
    settings: AppSettings,
    onBackground: (Boolean) -> Unit,
    onDeviceAlerts: (Boolean) -> Unit,
    onDailyLimit: (Int?) -> Unit,
) {
    val context = LocalContext.current
    var showLimit by rememberSaveable { mutableStateOf(false) }
    NetisPanel {
        Column {
            Text(stringResource(R.string.monitoring_title), Modifier.padding(start = 16.dp, top = 16.dp),
                style = MaterialTheme.typography.titleMedium)
            MonitorToggle(settings.backgroundMonitoring, onBackground, R.string.monitoring_background, R.string.monitoring_background_detail)
            MonitorToggle(settings.newDeviceNotifications, onDeviceAlerts, R.string.notification_channel_new_devices, R.string.notification_channel_new_devices_desc)
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.monitoring_daily_detail), style = MaterialTheme.typography.bodyMedium)
                val limit = settings.dailyUsageLimitMiB
                OutlinedButton(onClick = { showLimit = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (limit == null) stringResource(R.string.monitoring_limit_off) else
                        stringResource(R.string.monitoring_limit_value, limit))
                }
                TextButton(onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        // Some Android builds do not expose per-app notification settings.
                    }
                }) { Text(stringResource(R.string.monitoring_system_settings)) }
            }
        }
    }
    if (showLimit) {
        var input by rememberSaveable { mutableStateOf(settings.dailyUsageLimitMiB?.toString().orEmpty()) }
        val limit = parseDailyUsageLimit(input)
        AlertDialog(
            onDismissRequest = { showLimit = false },
            title = { Text(stringResource(R.string.monitoring_limit_title)) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.length <= 12) input = it },
                    label = { Text(stringResource(R.string.monitoring_limit_field)) },
                    supportingText = { Text(stringResource(R.string.monitoring_limit_help)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = input.isNotBlank() && limit == null,
                )
            },
            confirmButton = {
                TextButton(enabled = input.isBlank() || limit != null, onClick = {
                    onDailyLimit(limit)
                    showLimit = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showLimit = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun MonitorToggle(checked: Boolean, onChange: (Boolean) -> Unit, title: Int, detail: Int) {
    ListItem(
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(detail)) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}
