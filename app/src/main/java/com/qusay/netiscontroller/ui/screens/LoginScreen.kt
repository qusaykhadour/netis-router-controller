package com.qusay.netiscontroller.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.qusay.netiscontroller.ui.theme.NightBackground
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.fragment.app.FragmentActivity
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.StaticHostPolicy
import com.qusay.netiscontroller.data.security.BiometricCredentialStore
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.DeveloperSocialButtons
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.PulseDropdownPopup
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.components.PulsePopupOption
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.components.bringInputIntoViewWhen
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SplashHoldMillis = 1_400L
private val LoginTopPadding = 12.dp
private val LoginUtilityHeight = 60.dp
private val LoginMoveEase = CubicBezierEasing(.65f, 0f, .35f, 1f)

enum class LoginFailure {
    WRONG_CREDENTIALS,
    NETWORK,
    UNSUPPORTED_ROUTER,
    INVALID_HOST,
    INITIAL_PASSWORD_REQUIRED,
    UNKNOWN,
}

internal class LoginDraftStore : ViewModel() {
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
    var lookingUpPassword by remember(draft) { mutableStateOf(false) }
    var triedFirstTap by remember(draft, passwordManagerId) { mutableStateOf(false) }
    var manualEntryRequest by remember(draft) { mutableIntStateOf(0) }
    var passwordFocused by remember(detectedHost) { mutableStateOf(false) }
    var passwordVisible by remember(draft) { mutableStateOf(false) }
    var showHostDialog by remember { mutableStateOf(false) }
    var hostInput by remember { mutableStateOf(detectedHost.orEmpty()) }
    var hostError by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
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
    val vault = remember(context.applicationContext) { BiometricCredentialStore(context) }
    var hasVaultPassword by remember(vault, draft, passwordManagerId, biometricActivity) {
        mutableStateOf(passwordManagerId != null && biometricActivity != null &&
            vault.hasPassword(passwordManagerId) && biometricActivity.canUseBiometricVault())
    }
    val unlockText = VaultPromptText(
        stringResource(R.string.login_biometric_fill),
        stringResource(R.string.login_biometric_fill_description),
        stringResource(R.string.login_biometric_type_instead),
    )
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val pickerId = passwordManagerId.takeIf { formVisible && !isLoggingIn && !showHostDialog && !help &&
        onManagedPasswordLogin != null && hasPasswordForm }
    val currentPickerId by rememberUpdatedState(pickerId)
    val currentDraft by rememberUpdatedState(draft)
    val openPasswordPicker: ((Boolean) -> Boolean)? = if (activity != null && pickerId != null) {
        { useVault ->
            if (!lookingUpPassword) {
                triedFirstTap = true
                lookingUpPassword = true
                focus.clearFocus()
                keyboard?.hide()
                scope.launch {
                    try {
                        val value = if (useVault && biometricActivity != null) {
                            readBiometricRouterPassword(biometricActivity, vault, pickerId, unlockText)
                        } else getRouterPasswordCredential(activity, pickerId)?.password
                        if (currentDraft === draft && currentPickerId == pickerId) {
                            if (useVault) hasVaultPassword = vault.hasPassword(pickerId)
                            if (value == null) {
                                manualEntryRequest++
                            } else {
                                passwordVisible = false
                                filledAccount = pickerId
                                fromBiometricVault = useVault
                                password = value
                                focus.clearFocus()
                                keyboard?.hide()
                            }
                        }
                    } finally {
                        lookingUpPassword = false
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
        if (account == null || account == passwordManagerId) {
            passwordVisible = false
            focus.clearFocus()
            keyboard?.hide()
            if (account == null) onLogin(password, false) else onManagedPasswordLogin?.invoke(password, account, fromBiometricVault)
        }
    }
    val dockLogin = formVisible && passwordFocused && WindowInsets.isImeVisible &&
        auth !is AuthState.NeedsInitialPassword
    val loginAction: @Composable () -> Unit = { LoginActionButton(isLoggingIn, password.isNotBlank() && !lookingUpPassword, submit) }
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
        AnimatedVisibility(formVisible, enter = fadeIn(tween(500, delayMillis = 170, easing = LoginMoveEase)),
            exit = fadeOut(tween(220, easing = LoginMoveEase))) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val host = when (auth) {
            is AuthState.LoggedIn -> auth.host
            is AuthState.NeedsInitialPassword -> auth.host
            is AuthState.SessionExpired -> auth.host
            else -> detectedHost
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.pulse_welcome), fontSize = 32.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, color = colors.onBackground)
            val edit = stringResource(R.string.login_change_router)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.heightIn(min = 48.dp).semantics { contentDescription = edit }.clickable(enabled = !isLoggingIn) {
                    hostInput = host.orEmpty(); hostError = false; showHostDialog = true
                }, horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(listOfNotNull(detectedModel?.let { stringResource(R.string.router_brand_model, it) }, host).joinToString("  ·  ").ifBlank { edit }, color = colors.onSurfaceVariant, fontSize = 15.sp)
                    Glyph(Mark.Edit,16)
                }
            }
        }
        Spacer(Modifier.height(27.dp))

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
                     Text(passwordLabel, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp), textAlign = TextAlign.Center,
                        fontWeight=FontWeight.SemiBold, fontSize=17.sp, color=colors.onSurface)
                    val fieldShape = RoundedCornerShape(16.dp)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp)
                            .bringInputIntoViewWhen(passwordFocused)
                            .pulseOutline(fieldShape, colors.outline).background(colors.surfaceVariant, fieldShape)
                            .padding(start = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (hasVaultPassword) {
                            val biometricLabel = stringResource(R.string.login_biometric_fill)
                            Icon(
                                Icons.Rounded.Fingerprint, biometricLabel, tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(21.dp).clickable(
                                    enabled = openPasswordPicker != null && !lookingUpPassword,
                                    role = Role.Button,
                                ) { openPasswordPicker?.invoke(true) },
                            )
                        } else Glyph(Mark.Lock, 21, colors.onSurfaceVariant)
                        key(detectedHost) {
                            RouterPasswordField(password, {
                                if (it != password) {
                                    password = it
                                    fromBiometricVault = false
                                    if (it.isEmpty()) filledAccount = null
                                }
                            }, passwordLabel, !isLoggingIn, passwordVisible, Modifier.weight(1f),
                                onFocusChanged = { passwordFocused = it },
                                onCredentialTap = if (openPasswordPicker != null && !triedFirstTap) {
                                    { openPasswordPicker(hasVaultPassword) }
                                } else null,
                                promptActive = lookingUpPassword,
                                manualEntryRequest = manualEntryRequest,
                            )
                        }
                        val hint = stringResource(if (passwordVisible) R.string.login_hide_password else R.string.login_show_password)
                        IconButton(onClick = { passwordVisible = !passwordVisible }, enabled = !isLoggingIn && !lookingUpPassword, modifier = Modifier.semantics { contentDescription = hint }) {
                            if (passwordVisible) Icon(Icons.Default.VisibilityOff, null) else Glyph(Mark.Eye,22,colors.onSurfaceVariant)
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

                    Spacer(Modifier.height(8.dp))

                    TextButton(enabled = !isLoggingIn, onClick = { help=true }, modifier=Modifier.heightIn(min=54.dp)) {
                        Text(stringResource(R.string.pulse_forgot),fontSize=16.sp)
                    }
                    DeveloperSocialButtons(enabled = !isLoggingIn)
                }
        }
        if (!detectedVersion.isNullOrBlank()) Text(listOfNotNull(detectedModel,detectedVersion).joinToString("  /  "),Modifier.padding(top=32.dp),fontSize=12.sp,letterSpacing=1.4.sp,color=colors.onSurfaceVariant)
        }
        }
    }
    if (help && formVisible) {
        PulseGlassDialog(onDismissRequest={help=false}, title={Text(stringResource(R.string.pulse_forgot))},
            text={Text(stringResource(R.string.pulse_help))},confirmButton={TextButton(onClick={help=false}){Text(stringResource(R.string.dialog_confirm))}})
    }

    if (showHostDialog && formVisible) {
        PulseGlassDialog(
            onDismissRequest = { showHostDialog = false },
            acceptsTextInput = true,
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
                TextButton(enabled = !isLoggingIn, onClick = {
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

@Composable
private fun LoginActionButton(isLoggingIn: Boolean, hasPassword: Boolean, onLogin: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background == NightBackground
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).drawWithCache {
        val fill = angled(105f, size.width, size.height, 0f to if (dark) Color(0xff49bafd) else colors.primary,
            1f to if (dark) Color(0xff71e8ff) else colors.secondary)
        onDrawBehind { drawRect(fill) }
    }.clickable(enabled = !isLoggingIn && hasPassword, role = Role.Button, onClick = onLogin),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        if (isLoggingIn) {
            val spin by rememberInfiniteTransition(label = "Auth").animateFloat(0f, 360f,
                infiniteRepeatable(tween(660, easing = LinearEasing)), label = "Spinner")
            androidx.compose.foundation.Canvas(Modifier.size(21.dp)) {
                drawArc(colors.onPrimary, spin, 270f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
        Text(stringResource(if (isLoggingIn) R.string.pulse_signing else R.string.login), color = colors.onPrimary,
            fontSize = 19.sp, fontWeight = FontWeight.Bold)
        if (!isLoggingIn) Glyph(if (rtl) Mark.ArrowLeft else Mark.ArrowRight, 22, colors.onPrimary)
    }
}

@Composable
private fun LoginScene(
    formVisible: Boolean,
    leaving: Boolean,
    verifying: Boolean,
    scroll: ScrollState,
    artScrollOffset: () -> Int,
    center: () -> Float,
    reveal: () -> Float,
    footer: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    var viewportHeight by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().onSizeChanged { viewportHeight = it.height }) {
        val direction = LocalLayoutDirection.current
        val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        if (leaving || !LocalPulseCanvas.current) {
            Spacer(Modifier.matchParentSize().graphicsLayer { alpha = 1f - reveal() }.pulseBackground(force = true))
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(safe)) {
            val viewport = Modifier.weight(1f).fillMaxWidth()
            Box(when {
                footer != null -> viewport.clipToBounds()
                formVisible -> viewport.pulseScrollEdges(scroll, blur = false)
                else -> viewport
            }) {
                // Layer reads keep viewport and scroll updates out of the composition phase.
                RouterArt(verifying, Modifier.align(Alignment.TopCenter).graphicsLayer {
                    val anchoredY = LoginTopPadding.toPx() + LoginUtilityHeight.toPx() - artScrollOffset()
                    val windowCenterY = viewportHeight / 2f - safe.getTop(this) - size.height / 2f
                    val centerShiftX = (safe.getRight(this, direction) - safe.getLeft(this, direction)) / 2f
                    val progress = center()
                    val exit = reveal()
                    translationY = lerp(anchoredY, windowCenterY, progress)
                    translationX = centerShiftX * progress
                    scaleX = 1f + .40f * exit
                    scaleY = scaleX
                    alpha = 1f - exit
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                })
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(scroll, enabled = formVisible)
                        .padding(top = LoginTopPadding, bottom = PulseScrollBottomPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content,
                )
            }
            if (footer != null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.widthIn(max = 496.dp).fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp)) {
                        footer()
                    }
                }
            }
        }
        if (leaving) {
            // Home is drawn underneath, but cannot receive accidental taps before the reveal.
            Spacer(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            })
        }
    }
}

@Composable
private fun LoginUtilitySlot(visible: Boolean, appearance: AppAppearance, language: (AppLanguage) -> Unit, theme: (AppTheme) -> Unit) {
    Box(Modifier.fillMaxWidth().height(LoginUtilityHeight), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visible, enter = fadeIn(tween(460, delayMillis = 160)), exit = fadeOut(tween(160))) {
            PulseUtility(appearance, language, theme)
        }
    }
}

@Composable private fun PulseUtility(appearance: AppAppearance, language: (AppLanguage)->Unit, theme: (AppTheme)->Unit) {
    val c=MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(0) }
    val ar = appearance.language?.isRtl ?: (LocalLayoutDirection.current == LayoutDirection.Rtl)
    val lang = stringResource(R.string.appearance_language)
    val mode = stringResource(R.string.appearance_theme)
    val languageOptions = AppLanguage.entries.map { it to
        stringResource(if (it.isRtl) R.string.appearance_arabic else R.string.appearance_english) }
    val themeOptions = listOf(
        AppTheme.SYSTEM to stringResource(R.string.appearance_theme_system),
        AppTheme.LIGHT to stringResource(R.string.appearance_theme_light),
        AppTheme.DARK to stringResource(R.string.appearance_theme_dark),
    )
    Row(Modifier.widthIn(max=496.dp).fillMaxWidth().heightIn(min=60.dp).padding(horizontal=28.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
                Glyph(Mark.Logo); Text(stringResource(R.string.router_brand),fontWeight=FontWeight.Bold,fontSize=24.sp,letterSpacing=(-1.1).sp,color=c.onSurface)
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Box {
                Row(Modifier.heightIn(min=48.dp).semantics { contentDescription=lang }.clickable { menu=1 }.padding(horizontal=6.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
                    Glyph(Mark.Globe,18,c.onSurface); Text(stringResource(if(ar) R.string.appearance_arabic else R.string.appearance_english),fontSize=16.sp,color=c.onSurface); Glyph(Mark.Down,14,c.onSurface)
                }
                PulseDropdownPopup(expanded=menu==1,onDismissRequest={menu=0}) {
                    for ((v, label) in languageOptions) PulsePopupOption(label, v.isRtl == ar, { menu=0;language(v) })
                }
            }
            Box {
                IconButton(onClick={menu=2},modifier=Modifier.semantics { contentDescription=mode }) { Glyph(Mark.Mode,21,c.onSurface) }
                PulseDropdownPopup(expanded=menu==2,onDismissRequest={menu=0}) {
                    for ((v, label) in themeOptions) {
                        PulsePopupOption(label, appearance.theme == v, { menu=0;theme(v) })
                    }
                }
            }
        }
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
