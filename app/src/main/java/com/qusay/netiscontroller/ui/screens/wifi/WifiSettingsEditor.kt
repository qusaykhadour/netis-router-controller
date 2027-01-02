package com.qusay.netiscontroller.ui.screens.wifi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.qusay.netiscontroller.domain.wifi.WifiEnums
import com.qusay.netiscontroller.domain.wifi.WifiMode
import com.qusay.netiscontroller.domain.wifi.WifiSecurity
import com.qusay.netiscontroller.domain.wifi.WifiWidth
import com.qusay.netiscontroller.ui.components.PulseDropdownPopup
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.components.PulsePopupOption
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.screens.settings.Choice
import com.qusay.netiscontroller.ui.screens.settings.Toggle

private val securityCodes = WifiSecurity.entries.map { it.wireValue }
private val modeCodes = WifiMode.entries.map { it.wireValue }
private val widthCodes = WifiWidth.entries.map { it.wireValue }

@Composable
internal fun WifiSettingsEditor(settings: WifiSettings, canApply: Boolean,
    loadPassword: (suspend (WifiSettings) -> String?)? = null, onApply: (OperationRequest) -> Unit) {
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
    if (editing) WifiEditDialog(settings, canApply, loadPassword, onDismiss = { editing = false }) {
        editing = false
        onApply(it)
    }
}

@Composable
private fun WifiEditDialog(settings: WifiSettings, canApply: Boolean, loadPassword: (suspend (WifiSettings) -> String?)?,
    onDismiss: () -> Unit, onApply: (OperationRequest) -> Unit) {
    // Compose memory only. Neither the current nor replacement password enters saved state.
    var ssid by remember { mutableStateOf(settings.ssid) }
    var enabled by remember { mutableStateOf(settings.enabled) }
    var channel by remember { mutableStateOf(settings.channel) }
    var hidden by remember { mutableStateOf(settings.hidden) }
    var security by remember { mutableIntStateOf(settings.encrypt) }
    var mode by remember { mutableStateOf(settings.band) }
    var width by remember { mutableStateOf(settings.width) }
    var password by remember { mutableStateOf("") }
    var originalPassword by remember { mutableStateOf<String?>(null) }
    var touchedPassword by remember { mutableStateOf(false) }
    val readsPassword = settings.secured && !settings.isGuest && loadPassword != null
    var loadingPassword by remember { mutableStateOf(readsPassword) }
    var passwordVisible by remember { mutableStateOf(false) }
    var reviewing by remember { mutableStateOf(false) }
    LaunchedEffect(settings) {
        if (settings.secured && !settings.isGuest && loadPassword != null) {
            try {
                val current = loadPassword(settings)?.takeIf { it.isValidPassphrase() }
                originalPassword = current
                if (!touchedPassword && !reviewing && current != null) password = current
            } finally { loadingPassword = false }
        }
    }
    val secured = security != 0
    val edit = WifiEdit(ssid, enabled, channel, if (secured) password else "", hidden, security,
        mode.takeUnless { settings.isGuest }, width.takeUnless { settings.isGuest })
    val passwordChanged = secured && password != originalPassword.orEmpty()
    val canReview = settings.accepts(edit) && (settings.editedSettings(edit) != settings || passwordChanged)

    if (reviewing) {
        WifiConfirmDialog(settings, edit, passwordChanged, canApply, onCancel = { reviewing = false }) {
            if (canApply) settings.plan(edit)?.let(onApply)
        }
    } else {
        PulseGlassDialog(
            onDismissRequest = onDismiss,
            acceptsTextInput = true,
            title = { Text(stringResource(R.string.wifi_edit)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        shape = RoundedCornerShape(16.dp),
                         modifier = Modifier.fillMaxWidth().testTag("wifi-ssid").bringFocusedInputIntoView(),
                    )
                    Toggle(R.string.wifi_hidden_network, hidden) { hidden = it }
                    Choice(R.string.net_security, securityCodes.map { securityLabel(it).orEmpty() }, securityCodes.indexOf(security)) {
                        security = securityCodes[it]
                        passwordVisible = false
                     }
                     if (secured) OutlinedTextField(
                         value = password,
                         onValueChange = { touchedPassword = true; password = it },
                         label = { Text(stringResource(R.string.wifi_edit_password)) },
                         supportingText = {
                             val hint = when {
                                 touchedPassword -> R.string.wifi_password_hint
                                 loadingPassword -> R.string.wifi_loading_password
                                 originalPassword != null -> R.string.wifi_password_prefilled
                                 readsPassword -> R.string.wifi_password_read_failed
                                 else -> R.string.wifi_password_hint
                             }
                             Text(stringResource(hint))
                         },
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
                        shape = RoundedCornerShape(16.dp),
                        isError = password.isNotEmpty() && !password.isValidPassphrase(),
                         modifier = Modifier.fillMaxWidth().testTag("wifi-password").bringFocusedInputIntoView(),
                     )
                     if (!settings.isGuest) {
                         val modes = modeCodes.filter { code ->
                             code == mode || (code != WifiMode.B.wireValue && WifiEnums.isModeWidthPair(code, width))
                         }
                         val widths = widthCodes.filter { it == width || WifiEnums.isModeWidthPair(mode, it) }
                         Choice(R.string.wifi_mode_label, modes.map { modeLabel(it).orEmpty() }, modes.indexOfFirst { it == mode }) { mode = modes[it] }
                         Choice(R.string.channel_width, widths.map { widthLabel(it).orEmpty() }, widths.indexOfFirst { it == width }) { width = widths[it] }
                         WifiChannelPicker(channel, settings.channelOptions) { channel = it }
                    }
                }
            },
            confirmButton = {
                Button(enabled = canReview, onClick = { passwordVisible = false; reviewing = true },
                    modifier = Modifier.testTag("wifi-review")) { Text(stringResource(R.string.wifi_review)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun WifiChannelPicker(channel: Int?, options: List<Int>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wifi-channel")) {
            Text(stringResource(R.string.wifi_channel_selection, editChannelLabel(channel)))
        }
        PulseDropdownPopup(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                PulsePopupOption(editChannelLabel(option), channel == option,
                    { expanded = false; onSelect(option) }, Modifier.testTag("wifi-channel-$option"))
            }
        }
    }
}

@Composable
private fun WifiConfirmDialog(
    settings: WifiSettings,
    edit: WifiEdit,
    passwordChanged: Boolean,
    canApply: Boolean,
    onCancel: () -> Unit,
    onApply: () -> Unit,
) {
    val after = settings.editedSettings(edit)
    val unknown = stringResource(R.string.unavailable)
    PulseGlassDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Outlined.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.wifi_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.wifi_disconnect_warning), modifier = Modifier.testTag("wifi-disconnect-warning"),
                    style = MaterialTheme.typography.titleSmall)
                if (after.ssid != settings.ssid) WifiChange(R.string.ssid, settings.ssid, after.ssid)
                if (after.enabled != settings.enabled) WifiChange(R.string.wifi_network_enabled, enabledLabel(settings.enabled), enabledLabel(after.enabled))
                if (after.hidden != settings.hidden) WifiChange(R.string.wifi_hidden_network,
                    visibilityLabel(settings.hidden) ?: unknown, visibilityLabel(after.hidden) ?: unknown)
                if (after.encrypt != settings.encrypt) WifiChange(R.string.net_security, securityLabel(settings.encrypt) ?: unknown, securityLabel(after.encrypt) ?: unknown)
                if (after.band != settings.band) WifiChange(R.string.wifi_mode_label, modeLabel(settings.band) ?: unknown, modeLabel(after.band) ?: unknown)
                if (after.width != settings.width) WifiChange(R.string.channel_width, widthLabel(settings.width) ?: unknown, widthLabel(after.width) ?: unknown)
                if (after.channel != settings.channel) WifiChange(R.string.channel, editChannelLabel(settings.channel), editChannelLabel(after.channel))
                if (passwordChanged) Text(stringResource(R.string.wifi_password_masked))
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
                Text(stringResource(R.string.cancel))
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
