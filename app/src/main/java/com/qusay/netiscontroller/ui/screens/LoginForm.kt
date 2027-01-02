package com.qusay.netiscontroller.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.ui.components.DeveloperSocialButtons
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.bringInputIntoViewWhen
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme

@Composable
internal fun LoginFormContent(
    auth: AuthState,
    isLoggingIn: Boolean,
    failure: LoginFailure?,
    detectedHost: String?,
    detectedModel: String?,
    detectedVersion: String?,
    password: String,
    passwordVisible: Boolean,
    passwordFocused: Boolean,
    hasVaultPassword: Boolean,
    lookingUpPassword: Boolean,
    manualEntryRequest: Int,
    dockLogin: Boolean,
    canUseBiometricPicker: Boolean,
    onPasswordChange: (String) -> Unit,
    onPasswordFocusChange: (Boolean) -> Unit,
    onTogglePasswordVisible: () -> Unit,
    onBiometricClick: () -> Unit,
    onCredentialTap: (() -> Boolean)?,
    onEditHost: (String?) -> Unit,
    onRetry: () -> Unit,
    onOpenHelp: () -> Unit,
    onTryDemo: () -> Unit,
    loginAction: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val host = when (auth) {
            is AuthState.LoggedIn -> auth.host
            is AuthState.NeedsInitialPassword -> auth.host
            is AuthState.SessionExpired -> auth.host
            else -> detectedHost
        }
        LoginRouterHeader(
            host = host,
            detectedModel = detectedModel,
            isLoggingIn = isLoggingIn,
            onEditHost = { onEditHost(host) },
        )
        Spacer(Modifier.height(27.dp))

        if (auth is AuthState.NeedsInitialPassword) {
            InitialPasswordCard(host = auth.host, isLoggingIn = isLoggingIn, onRetry = onRetry)
        } else {
            LoginPasswordSection(
                auth = auth,
                isLoggingIn = isLoggingIn,
                failure = failure,
                detectedHost = detectedHost,
                password = password,
                passwordVisible = passwordVisible,
                passwordFocused = passwordFocused,
                hasVaultPassword = hasVaultPassword,
                lookingUpPassword = lookingUpPassword,
                manualEntryRequest = manualEntryRequest,
                dockLogin = dockLogin,
                canUseBiometricPicker = canUseBiometricPicker,
                onPasswordChange = onPasswordChange,
                onPasswordFocusChange = onPasswordFocusChange,
                onTogglePasswordVisible = onTogglePasswordVisible,
                onBiometricClick = onBiometricClick,
                onCredentialTap = onCredentialTap,
                loginAction = loginAction,
            )
        }
        val idle = !isLoggingIn && auth !is AuthState.LoggedIn
        TryDemoButton(enabled = idle && !lookingUpPassword, onClick = onTryDemo)
        if (auth !is AuthState.NeedsInitialPassword) {
            TextButton(enabled = idle, onClick = onOpenHelp, modifier = Modifier.heightIn(min = 54.dp)) {
                Text(stringResource(R.string.pulse_forgot), fontSize = 16.sp)
            }
            DeveloperSocialButtons(enabled = idle)
        }
        if (!detectedVersion.isNullOrBlank()) {
            Text(
                listOfNotNull(detectedModel, detectedVersion).joinToString("  /  "),
                Modifier.padding(top = 32.dp),
                fontSize = 12.sp,
                letterSpacing = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 0.sp else 1.4.sp,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TryDemoButton(enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.widthIn(max = 496.dp).fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 8.dp).heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        Text(stringResource(R.string.login_try_demo), fontSize = 16.sp, letterSpacing = 0.sp)
    }
}

@Composable
internal fun LoginRouterHeader(
    host: String?,
    detectedModel: String?,
    isLoggingIn: Boolean,
    onEditHost: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.pulse_welcome),
            fontSize = 32.sp,
            lineHeight = 46.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
        )
        val edit = stringResource(R.string.login_change_router)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                Modifier.heightIn(min = 48.dp).semantics { contentDescription = edit }
                    .clickable(enabled = !isLoggingIn, onClick = onEditHost),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    listOfNotNull(detectedModel?.let { stringResource(R.string.router_brand_model, it) }, host)
                        .joinToString("  ·  ").ifBlank { edit },
                    color = colors.onSurfaceVariant,
                    fontSize = 15.sp,
                )
                Glyph(Mark.Edit, 16)
            }
        }
    }
}

@Composable
internal fun InitialPasswordCard(
    host: String,
    isLoggingIn: Boolean,
    onRetry: () -> Unit,
) {
    InfoCard(title = stringResource(R.string.initial_password_title)) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.initial_password_message, host),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TextButton(onClick = onRetry, enabled = !isLoggingIn) {
            Text(stringResource(R.string.retry))
        }
    }
}

@Composable
internal fun LoginPasswordSection(
    auth: AuthState,
    isLoggingIn: Boolean,
    failure: LoginFailure?,
    detectedHost: String?,
    password: String,
    passwordVisible: Boolean,
    passwordFocused: Boolean,
    hasVaultPassword: Boolean,
    lookingUpPassword: Boolean,
    manualEntryRequest: Int,
    dockLogin: Boolean,
    canUseBiometricPicker: Boolean,
    onPasswordChange: (String) -> Unit,
    onPasswordFocusChange: (Boolean) -> Unit,
    onTogglePasswordVisible: () -> Unit,
    onBiometricClick: () -> Unit,
    onCredentialTap: (() -> Boolean)?,
    loginAction: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.widthIn(max = 496.dp).fillMaxWidth().padding(horizontal = 28.dp),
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

        val passwordLabel = stringResource(R.string.pulse_password)
        Text(
            passwordLabel,
            Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            color = colors.onSurface,
        )
        val fieldShape = RoundedCornerShape(16.dp)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp)
                .bringInputIntoViewWhen(passwordFocused)
                .pulseOutline(fieldShape, colors.outline).background(colors.surfaceVariant, fieldShape)
                .padding(start = if (hasVaultPassword) 0.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasVaultPassword) {
                val biometricLabel = stringResource(R.string.login_biometric_fill)
                FilledTonalIconButton(
                    onClick = onBiometricClick,
                    enabled = canUseBiometricPicker && !lookingUpPassword,
                ) {
                    Icon(Icons.Rounded.Fingerprint, biometricLabel, Modifier.size(28.dp))
                }
            } else {
                Glyph(Mark.Lock, 21, colors.onSurfaceVariant)
            }
            key(detectedHost) {
                RouterPasswordField(
                    password,
                    onPasswordChange,
                    passwordLabel,
                    !isLoggingIn,
                    passwordVisible,
                    Modifier.weight(1f),
                    onFocusChanged = onPasswordFocusChange,
                    onCredentialTap = onCredentialTap,
                    promptActive = lookingUpPassword,
                    manualEntryRequest = manualEntryRequest,
                )
            }
            val hint = stringResource(if (passwordVisible) R.string.login_hide_password else R.string.login_show_password)
            IconButton(
                onClick = onTogglePasswordVisible,
                enabled = !isLoggingIn && !lookingUpPassword,
                modifier = Modifier.semantics { contentDescription = hint },
            ) {
                if (passwordVisible) Icon(Icons.Default.VisibilityOff, null) else Glyph(Mark.Eye, 22, colors.onSurfaceVariant)
            }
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

        if (!dockLogin) {
            Spacer(Modifier.height(11.dp))
            loginAction()
        }
    }
}

private fun mapFailureToLogin(failure: ApiFailure): LoginFailure = when (failure) {
    ApiFailure.LoginRejected -> LoginFailure.WRONG_CREDENTIALS
    ApiFailure.RejectedHost -> LoginFailure.INVALID_HOST
    ApiFailure.InvalidResponse -> LoginFailure.UNSUPPORTED_ROUTER
    ApiFailure.SessionExpired,
    ApiFailure.NotAuthenticated -> LoginFailure.UNKNOWN
    is ApiFailure.Network,
    is ApiFailure.Http -> LoginFailure.NETWORK
}

@Preview(name = "Login Form EN Light", locale = "en", showBackground = true)
@Composable
private fun LoginFormPreviewEn() = LoginFormPreview(LayoutDirection.Ltr, dark = false)

@Preview(name = "Login Form AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun LoginFormPreviewAr() = LoginFormPreview(LayoutDirection.Rtl, dark = true)

@Composable
private fun LoginFormPreview(direction: LayoutDirection, dark: Boolean) {
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        NetisRouterTheme(darkTheme = dark, isRtl = direction == LayoutDirection.Rtl) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LoginRouterHeader(host = "192.168.1.1", detectedModel = "WF2409E", isLoggingIn = false, onEditHost = {})
                    Spacer(Modifier.height(16.dp))
                    InitialPasswordCard(host = "192.168.1.1", isLoggingIn = false, onRetry = {})
                    TryDemoButton(enabled = true, onClick = {})
                }
            }
        }
    }
}
