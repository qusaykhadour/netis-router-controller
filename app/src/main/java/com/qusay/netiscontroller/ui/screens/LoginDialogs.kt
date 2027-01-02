package com.qusay.netiscontroller.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.RouterPasswordSave
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme

@Composable
internal fun PasswordSaveDialog(
    activity: FragmentActivity,
    request: RouterPasswordSave,
    sessionIsCurrent: () -> Boolean,
    onFinish: (PasswordSaveResult) -> Unit,
) {
    var useProvider by remember(request, activity) { mutableStateOf(!activity.canUseBiometricVault()) }
    var saving by remember(request) { mutableStateOf(false) }
    val prompt = VaultPromptText(
        stringResource(R.string.login_biometric_save),
        stringResource(R.string.login_biometric_save_description),
        stringResource(R.string.cancel),
    )
    if (saving) LaunchedEffect(request, activity) {
        val result = saveVerifiedRouterPassword(activity, request, prompt, useProvider, sessionIsCurrent)
        if (result == PasswordSaveResult.VAULT_UNAVAILABLE) {
            useProvider = true
            saving = false
        } else {
            onFinish(result)
        }
    }
    val dismiss = { if (!saving) onFinish(PasswordSaveResult.DISMISSED) }
    PulseGlassDialog(
        onDismissRequest = dismiss,
        icon = { if (!useProvider) Icon(Icons.Rounded.Fingerprint, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(if (useProvider) stringResource(R.string.login_provider_save) else prompt.title) },
        text = { Text(if (useProvider) stringResource(R.string.login_provider_save_description) else prompt.description) },
        confirmButton = {
            Button(enabled = !saving, onClick = { saving = true }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = dismiss) { Text(prompt.cancel) }
        },
    )
}

@Composable
internal fun LoginHelpDialog(onDismiss: () -> Unit) {
    PulseGlassDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pulse_forgot)) },
        text = { Text(stringResource(R.string.pulse_help)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_confirm)) } },
    )
}

@Composable
internal fun LoginHostDialog(
    hostInput: String,
    hostError: Boolean,
    isLoggingIn: Boolean,
    onHostInputChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    PulseGlassDialog(
        onDismissRequest = onDismiss,
        acceptsTextInput = true,
        title = { Text(stringResource(R.string.dialog_router_address)) },
        text = {
            Column {
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = onHostInputChange,
                    label = { Text(stringResource(R.string.dialog_router_address)) },
                    modifier = Modifier.fillMaxWidth().bringFocusedInputIntoView(),
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                    isError = hostError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (hostError) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.host_invalid),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !isLoggingIn, onClick = onConfirm) {
                Text(stringResource(R.string.dialog_confirm))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Preview(name = "Host Dialog EN Light", locale = "en")
@Composable
private fun LoginHostDialogPreviewEn() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        NetisRouterTheme(darkTheme = false, isRtl = false) {
            LoginHostDialog("192.168.1.1", false, false, {}, {}, {})
        }
    }
}

@Preview(name = "Host Dialog AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LoginHostDialogPreviewAr() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NetisRouterTheme(darkTheme = true, isRtl = true) {
            LoginHostDialog("192.168.1.1", true, false, {}, {}, {})
        }
    }
}
