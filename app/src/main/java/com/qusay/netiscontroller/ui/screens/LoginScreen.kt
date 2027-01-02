package com.qusay.netiscontroller.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.StaticHostPolicy
import com.qusay.netiscontroller.data.security.BiometricCredentialStore
import com.qusay.netiscontroller.ui.PasswordLookup
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

private const val SplashHoldMillis = 1_400L

enum class LoginFailure {
    WRONG_CREDENTIALS,
    NETWORK,
    UNSUPPORTED_ROUTER,
    INVALID_HOST,
    INITIAL_PASSWORD_REQUIRED,
    UNKNOWN,
}

internal class LoginDraftStore : ViewModel() {
    val standaloneLookup = PasswordLookup { true }

    class Draft {
        val id = UUID.randomUUID().toString()
        val password = mutableStateOf("")
        val filledAccount = mutableStateOf<String?>(null)
        val fromBiometricVault = mutableStateOf(false)
    }

    private var savedDraft: Draft? = null

    // Save only an opaque ID; passwords must not go into the saved-instance-state Bundle.
    val saver = Saver<Draft, String>(
        save = { draft ->
            savedDraft = draft.takeIf { it.password.value.isNotEmpty() }
            savedDraft?.id
        },
        restore = { id -> savedDraft?.takeIf { it.id == id }?.also { savedDraft = null } },
    )

    fun newDraft(): Draft {
        savedDraft = null
        return Draft()
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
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
    appearance: AppAppearance = AppAppearance(),
    onLanguageChange: (AppLanguage) -> Unit = {},
    onThemeChange: (AppTheme) -> Unit = {},
    showSplash: Boolean = true,
    onSplashShown: () -> Unit = {},
    onExitFinished: () -> Unit = {},
    passwordManagerId: String? = null,
    onManagedPasswordLogin: ((String, String, Boolean) -> Unit)? = null,
    onTryDemo: () -> Unit = {},
    passwordLookup: PasswordLookup? = null,
) {
    val signedIn = auth is AuthState.LoggedIn
    val hasPasswordForm = !signedIn && auth !is AuthState.NeedsInitialPassword
    val draftStore = viewModel<LoginDraftStore>()
    val draft = key(detectedHost, hasPasswordForm) {
        rememberSaveable(saver = draftStore.saver) { draftStore.newDraft() }
    }
    var password by draft.password
    var filledAccount by draft.filledAccount
    var fromBiometricVault by draft.fromBiometricVault
    val lookup = passwordLookup ?: draftStore.standaloneLookup
    val lookingUpPassword = lookup.busy
    var triedFirstTap by remember(draft, passwordManagerId) { mutableStateOf(false) }
    var manualEntryRequest by remember(draft) { mutableIntStateOf(0) }
    var passwordFocused by remember(detectedHost) { mutableStateOf(false) }
    var passwordVisible by remember(draft) { mutableStateOf(false) }
    var showHostDialog by remember { mutableStateOf(false) }
    var hostInput by remember { mutableStateOf(detectedHost.orEmpty()) }
    var hostError by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var introduced by remember { mutableStateOf(!showSplash) }
    val splashFinished by rememberUpdatedState(onSplashShown)
    val loginExitFinished by rememberUpdatedState(onExitFinished)
    LaunchedEffect(Unit) {
        if (!introduced) {
            delay(SplashHoldMillis)
            introduced = true
            splashFinished()
        }
    }
    val formVisible = introduced && !signedIn
    val scroll = rememberScrollState()
    val center = remember { Animatable(if (formVisible) 0f else 1f) }
    val reveal = remember { Animatable(0f) }
    var exitScrollOffset by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(introduced, signedIn) {
        if (!introduced) return@LaunchedEffect
        if (signedIn) {
            // AnimatedVisibility removes the form before the art arrives at center.
            exitScrollOffset = scroll.value
            if (center.value < 1f) center.animateTo(1f, tween(480, easing = LoginMoveEase))
            reveal.animateTo(1f, tween(470, easing = LoginMoveEase))
            loginExitFinished()
        } else {
            exitScrollOffset = null
            reveal.snapTo(0f)
            center.animateTo(0f, tween(700, easing = LoginMoveEase))
        }
    }
    val context = LocalContext.current
    val activity = context.credentialActivity()
    val biometricActivity = activity as? FragmentActivity
    val appContext = context.applicationContext
    val vault by remember(appContext) { lazy { BiometricCredentialStore(appContext) } }
    var hasVaultPassword by remember(lookup, draft, passwordManagerId, biometricActivity, isLoggingIn) {
        mutableStateOf(hasPasswordForm && !isLoggingIn && lookup.vaultHint(passwordManagerId) { id ->
            // Sensor availability can be transient. Show the saved account, then require
            // strong authentication with the actual decryption cipher on every tap.
            biometricActivity != null && vault.hasPassword(id)
        })
    }
    val unlockText = VaultPromptText(
        stringResource(R.string.login_biometric_fill),
        stringResource(R.string.login_biometric_fill_description),
        stringResource(R.string.login_biometric_type_instead),
    )
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val pickerId = passwordManagerId.takeIf {
        formVisible && !isLoggingIn && !showHostDialog && !help &&
            onManagedPasswordLogin != null && hasPasswordForm
    }
    val currentPickerId by rememberUpdatedState(pickerId)
    val currentDraft by rememberUpdatedState(draft)
    val openPasswordPicker: ((Boolean) -> Boolean)? = if (activity != null && pickerId != null) {
        { useVault ->
            lookup.launch(scope) {
                triedFirstTap = true
                focus.clearFocus(force = true)
                keyboard?.hide()
                val value = if (useVault && biometricActivity != null) {
                    readBiometricRouterPassword(biometricActivity, vault, pickerId, unlockText)
                } else {
                    getRouterPasswordCredential(activity, pickerId)?.password
                }
                ensureActive()
                if (currentDraft === draft && currentPickerId == pickerId) {
                    if (useVault) hasVaultPassword = lookup.vaultHint(pickerId) { vault.hasPassword(it) }
                    if (value == null) {
                        manualEntryRequest++
                    } else {
                        manualEntryRequest = 0
                        passwordVisible = false
                        filledAccount = pickerId
                        fromBiometricVault = useVault
                        password = value
                        focus.clearFocus(force = true)
                        keyboard?.hide()
                    }
                }
            }
            true
        }
    } else null
    LaunchedEffect(passwordManagerId) {
        if (filledAccount != null && filledAccount != passwordManagerId) {
            password = ""
            filledAccount = null
            fromBiometricVault = false
        }
    }

    val submit: () -> Unit = {
        val account = filledAccount
        if (!lookup.busy && (account == null || account == passwordManagerId)) {
            passwordVisible = false
            focus.clearFocus()
            keyboard?.hide()
            if (account == null) onLogin(password, false) else onManagedPasswordLogin?.invoke(password, account, fromBiometricVault)
        }
    }
    val dockLogin = formVisible && passwordFocused && WindowInsets.isImeVisible &&
        auth !is AuthState.NeedsInitialPassword
    val loginAction: @Composable () -> Unit = {
        LoginActionButton(isLoggingIn, password.isNotBlank() && !lookingUpPassword, submit)
    }

    LoginScene(
        formVisible = formVisible,
        leaving = signedIn,
        verifying = isLoggingIn && !signedIn && password.isNotEmpty(),
        scroll = scroll,
        artScrollOffset = { exitScrollOffset ?: scroll.value },
        center = { center.value },
        reveal = { reveal.value },
        footer = if (dockLogin) loginAction else null,
    ) {
        LoginUtilitySlot(formVisible, appearance, onLanguageChange, onThemeChange)
        Spacer(Modifier.height(PulseRouterArtHeight))
        AnimatedVisibility(
            visible = formVisible,
            enter = fadeIn(tween(500, delayMillis = 170, easing = LoginMoveEase)),
            exit = fadeOut(tween(220, easing = LoginMoveEase)),
        ) {
            LoginFormContent(
                auth = auth,
                isLoggingIn = isLoggingIn,
                failure = failure,
                detectedHost = detectedHost,
                detectedModel = detectedModel,
                detectedVersion = detectedVersion,
                password = password,
                passwordVisible = passwordVisible,
                passwordFocused = passwordFocused,
                hasVaultPassword = hasVaultPassword,
                lookingUpPassword = lookingUpPassword,
                manualEntryRequest = manualEntryRequest,
                dockLogin = dockLogin,
                canUseBiometricPicker = openPasswordPicker != null,
                onPasswordChange = {
                    if (it != password) {
                        password = it
                        fromBiometricVault = false
                        if (it.isEmpty()) filledAccount = null
                    }
                },
                onPasswordFocusChange = { passwordFocused = it },
                onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                onBiometricClick = { openPasswordPicker?.invoke(true) },
                onCredentialTap = if (openPasswordPicker != null && !triedFirstTap) {
                    { openPasswordPicker(hasVaultPassword) }
                } else null,
                onEditHost = { host ->
                    hostInput = host.orEmpty()
                    hostError = false
                    showHostDialog = true
                },
                onRetry = onRetry,
                onOpenHelp = { help = true },
                onTryDemo = {
                    if (formVisible && !isLoggingIn && !lookup.busy) {
                        password = ""
                        filledAccount = null
                        fromBiometricVault = false
                        passwordVisible = false
                        focus.clearFocus()
                        keyboard?.hide()
                        onTryDemo()
                    }
                },
                loginAction = loginAction,
            )
        }
    }

    if (help && formVisible) {
        LoginHelpDialog(onDismiss = { help = false })
    }

    if (showHostDialog && formVisible) {
        LoginHostDialog(
            hostInput = hostInput,
            hostError = hostError,
            isLoggingIn = isLoggingIn,
            onHostInputChange = {
                hostInput = it
                hostError = false
            },
            onConfirm = {
                val normalized = StaticHostPolicy.normalizeHost(hostInput)
                if (normalized != null && StaticHostPolicy.isAllowedHost(normalized)) {
                    password = ""
                    filledAccount = null
                    fromBiometricVault = false
                    passwordVisible = false
                    showHostDialog = false
                    onConnectHost(normalized)
                } else {
                    hostError = true
                }
            },
            onDismiss = { showHostDialog = false },
        )
    }
}
