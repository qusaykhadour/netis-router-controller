package com.qusay.netiscontroller.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme

@Composable
internal fun AppearanceSettings(
    appearance: AppAppearance,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    val language = appearance.resolveLanguage(LocalConfiguration.current.locales[0]?.language)
    var open by rememberSaveable { mutableStateOf<Picker?>(null) }
    NetisPanel(modifier = modifier) {
        Column {
            AppearanceRow(R.string.appearance_language, language.label(), Icons.Outlined.Language) {
                open = Picker.LANGUAGE
            }
            AppearanceRow(R.string.appearance_theme, appearance.theme.label(), Icons.Outlined.DarkMode) {
                open = Picker.THEME
            }
        }
    }

    when (open) {
        Picker.LANGUAGE -> AppearanceDialog(
            title = R.string.appearance_language,
            options = AppLanguage.entries,
            selection = language,
            label = AppLanguage::label,
            onDismiss = { open = null },
            onSelect = { open = null; onLanguageChange(it) },
        )
        Picker.THEME -> AppearanceDialog(
            title = R.string.appearance_theme,
            options = AppTheme.entries,
            selection = appearance.theme,
            label = AppTheme::label,
            onDismiss = { open = null },
            onSelect = { open = null; onThemeChange(it) },
        )
        null -> Unit
    }
}

@Composable
private fun AppearanceRow(title: Int, value: Int, icon: ImageVector, onClick: () -> Unit) {
    PulseSettingsRow(
        title = stringResource(title),
        detail = stringResource(value),
        modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() },
            indication = PulsePressIndication, role = Role.Button, onClick = onClick),
        leading = { Icon(icon, null, tint = MaterialTheme.colorScheme.secondary) },
        trailing = { Icon(Icons.Default.KeyboardArrowDown, null) },
    )
}

@Composable
private fun <T> AppearanceDialog(
    title: Int,
    options: List<T>,
    selection: T,
    label: (T) -> Int,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
) {
    val localizedTitle = stringResource(title)
    val localizedCancel = stringResource(R.string.cancel)
    val localizedOptions = options.map { option -> option to stringResource(label(option)) }
    PulseGlassDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedTitle) },
        flushBody = true,
        text = {
            Column(Modifier.selectableGroup()) {
                for ((option, localizedLabel) in localizedOptions) {
                    PulsePopupOption(localizedLabel, selection == option, { onSelect(option) })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(localizedCancel) } },
    )
}

private enum class Picker { LANGUAGE, THEME }

private fun AppLanguage.label() = when (this) {
    AppLanguage.ARABIC -> R.string.appearance_arabic
    AppLanguage.ENGLISH -> R.string.appearance_english
}

private fun AppTheme.label() = when (this) {
    AppTheme.SYSTEM -> R.string.appearance_theme_system
    AppTheme.LIGHT -> R.string.appearance_theme_light
    AppTheme.DARK -> R.string.appearance_theme_dark
}
