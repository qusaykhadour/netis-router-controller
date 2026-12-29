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
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.qusay.netiscontroller.ui.theme.NightBackground
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.StaticHostPolicy
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.ui.components.InfoCard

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
    var help by remember { mutableStateOf(false) }
    val dark = colors.background == NightBackground
    val move = CubicBezierEasing(.23f,.75f,.22f,1.03f)
    val automatic = isLoggingIn && rememberPasswordEnabled && password.isEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pulseBackground(login = true)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PulseUtility(appearance, onLanguageChange, onThemeChange)
        RouterArt(automatic)
        val host = when (auth) {
            is AuthState.LoggedIn -> auth.host
            is AuthState.NeedsInitialPassword -> auth.host
            is AuthState.SessionExpired -> auth.host
            else -> detectedHost
        }
        Column(Modifier.pulseIn(delay = 120, easing = move), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.pulse_welcome), fontSize = 32.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, color = colors.onBackground)
            val edit = stringResource(R.string.login_change_router)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.heightIn(min = 48.dp).semantics { contentDescription = edit }.clickable(enabled = !isLoggingIn) {
                    hostInput = host.orEmpty(); hostError = false; showHostDialog = true
                }, horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(listOfNotNull(detectedModel?.let { "Netis $it" }, host).joinToString("  ·  ").ifBlank { edit }, color = colors.onSurfaceVariant, fontSize = 15.sp)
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
                    modifier = Modifier.widthIn(max = 496.dp).fillMaxWidth().padding(horizontal = 28.dp).pulseIn(delay = 210, easing = move),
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
                    Text(passwordLabel, Modifier.fillMaxWidth().padding(bottom = 8.dp), fontWeight=FontWeight.SemiBold, fontSize=17.sp, color=colors.onSurface)
                    OutlinedTextField(
                        value = password,
                        enabled = !isLoggingIn,
                        leadingIcon = { Glyph(Mark.Lock,21,colors.onSurfaceVariant) },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surfaceVariant, unfocusedContainerColor = colors.surfaceVariant,
                            unfocusedBorderColor = if (dark) Color(0x47a0ccec) else colors.outlineVariant,
                        ),
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).semantics { contentDescription = passwordLabel },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            val hint = stringResource(if (passwordVisible) R.string.login_hide_password else R.string.login_show_password)
                            IconButton(onClick = { passwordVisible = !passwordVisible }, modifier = Modifier.semantics { contentDescription = hint }) {
                                if (passwordVisible) Icon(Icons.Default.VisibilityOff, null) else Glyph(Mark.Eye,22,colors.onSurfaceVariant)
                            }
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min=69.dp).toggleable(rememberPassword, enabled = !isLoggingIn, role=Role.Switch) { rememberPassword = it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.pulse_remember),Modifier.weight(1f),fontSize=16.sp,color=colors.onSurface)
                        val shift by animateDpAsState(if (rememberPassword) 18.dp else 0.dp,tween(200,easing=cssEase),label="Remember")
                        Box(Modifier.size(43.dp,25.dp).background(if(rememberPassword) colors.primary else if(dark) Color(0xff526479) else colors.outline,RoundedCornerShape(30.dp)).padding(4.dp)) {
                            Box(Modifier.offset(x=shift).size(17.dp).background(if(rememberPassword) colors.onPrimary else Color.White, RoundedCornerShape(50)))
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

                    Spacer(Modifier.height(11.dp))
                    Row(Modifier.fillMaxWidth().heightIn(min=58.dp).clip(RoundedCornerShape(16.dp)).drawWithCache {
                        val fill = angled(105f,size.width,size.height,0f to if(dark) Color(0xff49bafd) else colors.primary,1f to if(dark) Color(0xff71e8ff) else colors.secondary)
                        onDrawBehind { drawRect(fill) }
                    }.clickable(enabled = !isLoggingIn && password.isNotBlank(),role=Role.Button) {
                        passwordVisible=false; onLogin(password,rememberPassword)
                    }, horizontalArrangement = Arrangement.spacedBy(12.dp,Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        if (isLoggingIn) {
                            val spin by rememberInfiniteTransition(label="Auth").animateFloat(0f,360f,infiniteRepeatable(tween(660,easing=LinearEasing)),label="Spinner")
                            androidx.compose.foundation.Canvas(Modifier.size(21.dp)) { drawArc(colors.onPrimary,spin,270f,false,style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }
                        }
                        Text(stringResource(if(automatic) R.string.pulse_auto else if(isLoggingIn) R.string.pulse_signing else R.string.login), color=colors.onPrimary,fontSize=19.sp,fontWeight=FontWeight.Bold)
                        if(!isLoggingIn) Glyph(Mark.Arrow,22,colors.onPrimary)
                    }

                    Spacer(Modifier.height(8.dp))

                    TextButton(enabled = !isLoggingIn, onClick = { help=true }, modifier=Modifier.heightIn(min=54.dp)) {
                        Text(stringResource(R.string.pulse_forgot),fontSize=16.sp)
                    }
                }
        }
        if (!detectedVersion.isNullOrBlank()) Text(listOfNotNull(detectedModel,detectedVersion).joinToString("  /  "),Modifier.padding(top=32.dp),fontSize=12.sp,letterSpacing=1.4.sp,color=colors.onSurfaceVariant)
    }
    if (help) {
        AlertDialog(onDismissRequest={help=false}, title={Text(stringResource(R.string.pulse_forgot))},
            text={Text(stringResource(R.string.pulse_help))},confirmButton={TextButton(onClick={help=false}){Text(stringResource(R.string.dialog_confirm))}})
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

@Composable private fun PulseUtility(appearance: AppAppearance, language: (AppLanguage)->Unit, theme: (AppTheme)->Unit) {
    val c=MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(0) }
    val ar = appearance.language?.isRtl ?: (LocalLayoutDirection.current == LayoutDirection.Rtl)
    val lang = stringResource(R.string.appearance_language)
    val mode = stringResource(R.string.appearance_theme)
    Row(Modifier.widthIn(max=496.dp).fillMaxWidth().heightIn(min=60.dp).padding(horizontal=28.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
                Glyph(Mark.Logo); Text("Netis",fontWeight=FontWeight.Bold,fontSize=24.sp,letterSpacing=(-1.1).sp,color=c.onSurface)
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Box {
                Row(Modifier.heightIn(min=48.dp).semantics { contentDescription=lang }.clickable { menu=1 }.padding(horizontal=6.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
                    Glyph(Mark.Globe,18,c.onSurface); Text(stringResource(if(ar) R.string.appearance_arabic else R.string.appearance_english),fontSize=16.sp,color=c.onSurface); Glyph(Mark.Down,14,c.onSurface)
                }
                DropdownMenu(expanded=menu==1,onDismissRequest={menu=0}) {
                    for (v in AppLanguage.values()) DropdownMenuItem(text={Text(stringResource(if(v.isRtl) R.string.appearance_arabic else R.string.appearance_english))},onClick={menu=0;language(v)})
                }
            }
            Box {
                IconButton(onClick={menu=2},modifier=Modifier.semantics { contentDescription=mode }) { Glyph(Mark.Mode,21,c.onSurface) }
                DropdownMenu(expanded=menu==2,onDismissRequest={menu=0}) {
                    for ((v,id) in listOf(AppTheme.SYSTEM to R.string.appearance_theme_system,AppTheme.LIGHT to R.string.appearance_theme_light,AppTheme.DARK to R.string.appearance_theme_dark)) {
                        DropdownMenuItem(text={Text(stringResource(id))},onClick={menu=0;theme(v)},modifier=Modifier.semantics { selected=appearance.theme==v })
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
