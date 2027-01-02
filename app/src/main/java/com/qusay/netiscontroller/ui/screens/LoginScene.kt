package com.qusay.netiscontroller.ui.screens

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.ui.components.PulseDropdownPopup
import com.qusay.netiscontroller.ui.components.PulsePopupOption
import com.qusay.netiscontroller.ui.theme.LocalPulseColors
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme

internal val LoginTopPadding = 12.dp
internal val LoginUtilityHeight = 60.dp
internal val LoginMoveEase = CubicBezierEasing(.65f, 0f, .35f, 1f)

@Composable
internal fun LoginActionButton(isLoggingIn: Boolean, hasPassword: Boolean, onLogin: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalPulseColors.current.isDark
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).drawWithCache {
            val fill = angled(
                105f, size.width, size.height,
                0f to if (dark) Color(0xff49bafd) else colors.primary,
                1f to if (dark) Color(0xff71e8ff) else colors.secondary,
            )
            onDrawBehind { drawRect(fill) }
        }.clickable(enabled = !isLoggingIn && hasPassword, role = Role.Button, onClick = onLogin),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoggingIn) {
            val spin by rememberInfiniteTransition(label = "Auth").animateFloat(
                0f, 360f,
                infiniteRepeatable(tween(660, easing = LinearEasing)), label = "Spinner",
            )
            Canvas(Modifier.size(21.dp)) {
                drawArc(colors.onPrimary, spin, 270f, false, style = Stroke(2.dp.toPx()))
            }
        }
        Text(
            stringResource(if (isLoggingIn) R.string.pulse_signing else R.string.login),
            color = colors.onPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
        )
        if (!isLoggingIn) Glyph(if (rtl) Mark.ArrowLeft else Mark.ArrowRight, 22, colors.onPrimary)
    }
}

@Composable
internal fun LoginScene(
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
            Box(
                when {
                    footer != null -> viewport.clipToBounds()
                    formVisible -> viewport.pulseScrollEdges(scroll, blur = false)
                    else -> viewport
                },
            ) {
                // Layer reads keep viewport and scroll updates out of the composition phase.
                RouterArt(
                    verifying,
                    Modifier.align(Alignment.TopCenter).graphicsLayer {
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
                    },
                )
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
            Spacer(
                Modifier.matchParentSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                },
            )
        }
    }
}

@Composable
internal fun LoginUtilitySlot(
    visible: Boolean,
    appearance: AppAppearance,
    language: (AppLanguage) -> Unit,
    theme: (AppTheme) -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(LoginUtilityHeight), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visible, enter = fadeIn(tween(460, delayMillis = 160)), exit = fadeOut(tween(160))) {
            PulseUtility(appearance, language, theme)
        }
    }
}

@Composable
internal fun PulseUtility(
    appearance: AppAppearance,
    language: (AppLanguage) -> Unit,
    theme: (AppTheme) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var menu by remember { mutableIntStateOf(0) }
    val ar = appearance.language?.isRtl ?: (LocalLayoutDirection.current == LayoutDirection.Rtl)
    val lang = stringResource(R.string.appearance_language)
    val mode = stringResource(R.string.appearance_theme)
    val languageOptions = AppLanguage.entries.map {
        it to stringResource(if (it.isRtl) R.string.appearance_arabic else R.string.appearance_english)
    }
    val themeOptions = listOf(
        AppTheme.SYSTEM to stringResource(R.string.appearance_theme_system),
        AppTheme.LIGHT to stringResource(R.string.appearance_theme_light),
        AppTheme.DARK to stringResource(R.string.appearance_theme_dark),
    )
    Row(
        Modifier.widthIn(max = 496.dp).fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 28.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Mark.Logo)
                Text(
                    stringResource(R.string.router_brand),
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    letterSpacing = if (ar) 0.sp else (-1.1).sp,
                    color = c.onSurface,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box {
                Row(
                    Modifier.heightIn(min = 48.dp).semantics { contentDescription = lang }
                        .clickable { menu = 1 }.padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(Mark.Globe, 18, c.onSurface)
                    Text(
                        stringResource(if (ar) R.string.appearance_arabic else R.string.appearance_english),
                        fontSize = 16.sp,
                        color = c.onSurface,
                    )
                    Glyph(Mark.Down, 14, c.onSurface)
                }
                PulseDropdownPopup(expanded = menu == 1, onDismissRequest = { menu = 0 }) {
                    for ((v, label) in languageOptions) PulsePopupOption(label, v.isRtl == ar, { menu = 0; language(v) })
                }
            }
            Box {
                IconButton(onClick = { menu = 2 }, modifier = Modifier.semantics { contentDescription = mode }) {
                    Glyph(Mark.Mode, 21, c.onSurface)
                }
                PulseDropdownPopup(expanded = menu == 2, onDismissRequest = { menu = 0 }) {
                    for ((v, label) in themeOptions) {
                        PulsePopupOption(label, appearance.theme == v, { menu = 0; theme(v) })
                    }
                }
            }
        }
    }
}

@Preview(name = "Login Chrome EN Light", locale = "en", showBackground = true)
@Composable
private fun LoginChromePreviewEn() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        NetisRouterTheme(darkTheme = false, isRtl = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    PulseUtility(AppAppearance(AppLanguage.ENGLISH, AppTheme.LIGHT), {}, {})
                    LoginActionButton(isLoggingIn = false, hasPassword = true, onLogin = {})
                }
            }
        }
    }
}

@Preview(name = "Login Chrome AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun LoginChromePreviewAr() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NetisRouterTheme(darkTheme = true, isRtl = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    PulseUtility(AppAppearance(AppLanguage.ARABIC, AppTheme.DARK), {}, {})
                    LoginActionButton(isLoggingIn = false, hasPassword = true, onLogin = {})
                }
            }
        }
    }
}
