package com.qusay.netiscontroller.ui.screens.wifi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.WifiEdit
import com.qusay.netiscontroller.data.operations.WifiSettings
import com.qusay.netiscontroller.data.operations.isValidPassphrase
import com.qusay.netiscontroller.data.operations.isValidSsid

@Composable
internal fun WifiSettingsEditor(settings: WifiSettings, canApply: Boolean, onApply: (OperationRequest) -> Unit) {
    var editing by remember(settings) { mutableStateOf(false) }
    FilledTonalButton(
        modifier = Modifier.fillMaxWidth().testTag("wifi-edit"),
        onClick = { editing = true },
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Edit, contentDescription = null)
            Text(stringResource(R.string.wifi_edit))
        }
    }
    if (editing) WifiEditDialog(settings, canApply, onDismiss = { editing = false }) {
        editing = false
        onApply(it)
    }
}

@Composable
private fun WifiEditDialog(settings: WifiSettings, canApply: Boolean, onDismiss: () -> Unit, onApply: (OperationRequest) -> Unit) {
    // Session-only draft: the new password never goes into saved state or the ViewModel.
    var ssid by remember { mutableStateOf(settings.ssid) }
    var enabled by remember { mutableStateOf(settings.enabled) }
    var channel by remember { mutableStateOf(settings.channel) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var reviewing by remember { mutableStateOf(false) }
    val channelValid = settings.isGuest || channel?.let { it in 0..13 } == true
    val canReview = ssid.isValidSsid() && channelValid && if (settings.secured) {
        password.isValidPassphrase()
    } else {
        ssid != settings.ssid || enabled != settings.enabled || channel != settings.channel
    }

    if (reviewing) {
        WifiConfirmDialog(settings, ssid, enabled, channel, canApply, onCancel = { reviewing = false }) {
            if (canApply) settings.plan(WifiEdit(ssid, enabled, channel, password))?.let(onApply)
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.wifi_edit)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val enabledLabel = stringResource(R.string.wifi_network_enabled)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(enabledLabel, modifier = Modifier.weight(1f))
                        Switch(checked = enabled, onCheckedChange = { enabled = it },
                            modifier = Modifier.testTag("wifi-enabled").semantics { contentDescription = enabledLabel })
                    }
                    OutlinedTextField(
                        value = ssid,
                        onValueChange = { ssid = it },
                        label = { Text(stringResource(R.string.ssid)) },
                        isError = !ssid.isValidSsid(),
                        supportingText = { if (!ssid.isValidSsid()) Text(stringResource(R.string.wifi_ssid_error)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("wifi-ssid"),
                    )
                    if (!settings.isGuest) WifiChannelPicker(channel) { channel = it }
                    if (settings.secured) OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.wifi_edit_password)) },
                        supportingText = { Text(stringResource(R.string.wifi_password_hint)) },
                        trailingIcon = {
                            val label = if (passwordVisible) R.string.login_hide_password else R.string.login_show_password
                            IconButton(onClick = { passwordVisible = !passwordVisible },
                                modifier = Modifier.testTag(if (passwordVisible) "wifi-hide-password" else "wifi-show-password")) {
                                Icon(if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = stringResource(label))
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        isError = password.isNotEmpty() && !password.isValidPassphrase(),
                        modifier = Modifier.fillMaxWidth().testTag("wifi-password"),
                    )
                }
            },
            confirmButton = {
                Button(enabled = canReview, onClick = { passwordVisible = false; reviewing = true },
                    modifier = Modifier.testTag("wifi-review")) { Text(stringResource(R.string.wifi_review)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

@Composable
private fun WifiChannelPicker(channel: Int?, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().testTag("wifi-channel")) {
            Text(stringResource(R.string.wifi_channel_selection, editChannelLabel(channel)))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (0..13).forEach { option ->
                DropdownMenuItem(text = { Text(editChannelLabel(option)) },
                    onClick = { expanded = false; onSelect(option) }, modifier = Modifier.testTag("wifi-channel-$option"))
            }
        }
    }
}

@Composable
private fun WifiConfirmDialog(
    settings: WifiSettings,
    ssid: String,
    enabled: Boolean,
    channel: Int?,
    canApply: Boolean,
    onCancel: () -> Unit,
    onApply: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Outlined.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.wifi_confirm_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.wifi_disconnect_warning), modifier = Modifier.testTag("wifi-disconnect-warning"),
                    style = MaterialTheme.typography.titleSmall)
                if (ssid != settings.ssid) WifiChange(R.string.ssid, settings.ssid, ssid)
                if (enabled != settings.enabled) WifiChange(R.string.wifi_network_enabled, enabledLabel(settings.enabled), enabledLabel(enabled))
                if (channel != settings.channel) WifiChange(R.string.channel, editChannelLabel(settings.channel), editChannelLabel(channel))
                if (settings.secured) Text(stringResource(R.string.wifi_password_masked))
                if (!canApply) Text(stringResource(R.string.wifi_write_unavailable), modifier = Modifier.testTag("wifi-write-unavailable"))
            }
        },
        confirmButton = {
            Button(onClick = onApply, enabled = canApply, modifier = Modifier.testTag("wifi-confirm-apply")) {
                Text(stringResource(R.string.wifi_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, modifier = Modifier.testTag("wifi-confirm-cancel")) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun WifiChange(label: Int, before: String, after: String) {
    Text(stringResource(R.string.wifi_change_summary, stringResource(label), before, after))
}

@Composable
private fun enabledLabel(enabled: Boolean) = stringResource(if (enabled) R.string.value_enabled else R.string.value_disabled)

@Composable
private fun editChannelLabel(channel: Int?): String = when (channel) {
    null -> stringResource(R.string.unavailable)
    0 -> stringResource(R.string.value_auto)
    else -> channel.toString()
}
