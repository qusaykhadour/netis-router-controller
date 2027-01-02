package com.qusay.netiscontroller.ui.theme

import android.app.Activity
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.qusay.netiscontroller.data.prefs.AppAppearance

@Composable
internal fun RouterPresentation(appearance: AppAppearance, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val systemLocale = configuration.locales[0]
    val language = appearance.resolveLanguage(systemLocale?.language)
    val locale = appearance.resourceLocale(systemLocale)
    val localizedConfiguration = remember(configuration, locale) {
        Configuration(configuration).apply { setLocale(locale) }
    }
    // Android resolves the locale-qualified resources; keep the Activity as the base for Hilt.
    val localizedContext = remember(context, localizedConfiguration) {
        ContextThemeWrapper(context, context.theme).apply {
            applyOverrideConfiguration(localizedConfiguration)
        }
    }
    val dark = appearance.theme.usesDarkColors(isSystemInDarkTheme())
    val window = (context as? Activity)?.window
    SideEffect {
        if (window != null) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfiguration,
        LocalLayoutDirection provides if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        NetisRouterTheme(darkTheme = dark, isRtl = language.isRtl) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
        }
    }
}
