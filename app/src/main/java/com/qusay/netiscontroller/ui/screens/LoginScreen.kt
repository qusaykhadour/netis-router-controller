package com.qusay.netiscontroller.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.StaticHostPolicy
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.AppearanceSettings
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.NetisPanel
import com.qusay.netiscontroller.ui.theme.successAccent

enum class LoginFailure {
    WRONG_CREDENTIALS,
    NETWORK,
    UNSUPPORTED_ROUTER,
    INVALID_HOST,
    INITIAL_PASSWORD_REQUIRED,
    UNKNOWN,
}

@Composable
fun LoginScreen(
    auth: AuthState,
    isLoggingIn: Boolean,
    failure: LoginFailure?,
    detectedHost: String?,
    detectedModel: String?,
    detectedVersion: String?,
    onLogin: (String, Boolean) -> Unit,
    onConnectHost: (String) -> Unit,
    onRetry: () -> Unit,
    rememberPasswordEnabled: Boolean = false,
    appearance: AppAppearance = AppAppearance(),
    onLanguageChange: (AppLanguage) -> Unit = {},
    onThemeChange: (AppTheme) -> Unit = {},
) {
    var password by remember(detectedHost) { mutableStateOf("") }
    var rememberPassword by remember(rememberPasswordEnabled) { mutableStateOf(rememberPasswordEnabled) }
    var passwordVisible by remember { mutableStateOf(false) }
    var showHostDialog by remember { mutableStateOf(false) }
    var hostInput by remember { mutableStateOf(detectedHost.orEmpty()) }
    var hostError by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val discovered = !detectedModel.isNullOrBlank() && failure != LoginFailure.NETWORK && auth !is AuthState.Failed

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.background, colors.background)))
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NetisPanel(color = colors.surface, featured = true) {
            Icon(
                imageVector = Icons.Default.Router,
                contentDescription = null,
                modifier = Modifier.padding(18.dp).size(40.dp),
                tint = colors.primary,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(stringResource(R.string.login_local_access), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = if (discovered) successAccent.copy(alpha = 0.10f) else colors.surfaceVariant,
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.size(8.dp), shape = androidx.compose.foundation.shape.CircleShape, color = if (discovered) successAccent else colors.outline) {}
                Text(
                    stringResource(if (discovered) R.string.login_router_detected else R.string.login_router_pending),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (discovered) successAccent else colors.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        AppearanceSettings(appearance, onLanguageChange, onThemeChange, Modifier.widthIn(max = 440.dp).fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        val host = when (auth) {
            is AuthState.LoggedIn -> auth.host
            is AuthState.NeedsInitialPassword -> auth.host
            is AuthState.SessionExpired -> auth.host
            else -> detectedHost
        }
        if (!host.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.login_detected_host, host),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        if (!detectedModel.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.login_detected_model, detectedModel),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!detectedVersion.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.login_detected_version, detectedVersion),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(24.dp))

        if (auth is AuthState.NeedsInitialPassword) {
            InfoCard(title = stringResource(R.string.initial_password_title)) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.initial_password_message, auth.host),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(onClick = onRetry, enabled = !isLoggingIn) {
                    Text(stringResource(R.string.retry))
                }
            }
        } else {
            NetisPanel(
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                featured = true,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (auth is AuthState.SessionExpired) {
                        Text(
                            text = stringResource(R.string.session_expired_notice),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }

                    OutlinedTextField(
                        value = password,
                        enabled = !isLoggingIn,
                        leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                        shape = MaterialTheme.shapes.small,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.password)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = stringResource(
                                        if (passwordVisible) R.string.login_hide_password else R.string.login_show_password,
                                    ),
                                )
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = rememberPassword,
                            enabled = !isLoggingIn,
                            onCheckedChange = { rememberPassword = it },
                        )
                        Text(
                            text = stringResource(R.string.login_remember),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    val failureMessage = when (failure ?: (auth as? AuthState.Failed)?.reason?.let(::mapFailureToLogin)) {
                        LoginFailure.WRONG_CREDENTIALS -> stringResource(R.string.login_failed_wrong_credentials)
                        LoginFailure.NETWORK -> stringResource(R.string.login_failed_network)
                        LoginFailure.UNSUPPORTED_ROUTER -> stringResource(R.string.login_failed_unsupported_router)
                        LoginFailure.INVALID_HOST -> stringResource(R.string.login_failed_invalid_host)
                        LoginFailure.INITIAL_PASSWORD_REQUIRED -> stringResource(R.string.login_failed_initial_password)
                        LoginFailure.UNKNOWN -> stringResource(R.string.login_failed_unknown)
                        null -> null
                    }
                    if (failureMessage != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = failureMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    Button(
                        onClick = { onLogin(password, rememberPassword) },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = MaterialTheme.shapes.medium,
                        enabled = !isLoggingIn && password.isNotBlank(),
                    ) {
                        if (isLoggingIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(stringResource(R.string.login), style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    TextButton(enabled = !isLoggingIn, onClick = {
                        hostInput = host.orEmpty()
                        hostError = false
                        showHostDialog = true
                    }) {
                        Text(stringResource(R.string.login_change_router))
                    }
                }
            }
        }
    }

    if (showHostDialog) {
        AlertDialog(
            onDismissRequest = { showHostDialog = false },
            title = { Text(stringResource(R.string.dialog_router_address)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = {
                            hostInput = it
                            hostError = false
                        },
                        label = { Text(stringResource(R.string.dialog_router_address)) },
                        singleLine = true,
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
                TextButton(enabled = !isLoggingIn, onClick = {
                    val normalized = StaticHostPolicy.normalizeHost(hostInput)
                    if (normalized != null && StaticHostPolicy.isAllowedHost(normalized)) {
                        showHostDialog = false
                        onConnectHost(normalized)
                    } else {
                        hostError = true
                    }
                }) {
                    Text(stringResource(R.string.dialog_confirm))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showHostDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private fun mapFailureToLogin(failure: com.qusay.netiscontroller.data.router.ApiFailure): LoginFailure = when (failure) {
    com.qusay.netiscontroller.data.router.ApiFailure.LoginRejected -> LoginFailure.WRONG_CREDENTIALS
    com.qusay.netiscontroller.data.router.ApiFailure.RejectedHost -> LoginFailure.INVALID_HOST
    com.qusay.netiscontroller.data.router.ApiFailure.InvalidResponse -> LoginFailure.UNSUPPORTED_ROUTER
    com.qusay.netiscontroller.data.router.ApiFailure.SessionExpired,
    com.qusay.netiscontroller.data.router.ApiFailure.NotAuthenticated -> LoginFailure.UNKNOWN
    is com.qusay.netiscontroller.data.router.ApiFailure.Network,
    is com.qusay.netiscontroller.data.router.ApiFailure.Http -> LoginFailure.NETWORK
}
