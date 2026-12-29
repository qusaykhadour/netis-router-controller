package com.qusay.netiscontroller.ui.screens.settings

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.qusay.netiscontroller.ui.screens.pulseBackground
import com.qusay.netiscontroller.ui.screens.pulseIn
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.ui.components.AppearanceSettings
import com.qusay.netiscontroller.ui.components.NetisPanel
import com.qusay.netiscontroller.ui.screens.export.ExportAction
import com.qusay.netiscontroller.ui.screens.export.ExportMessage
import com.qusay.netiscontroller.ui.screens.export.ExportSection

@Composable
fun SettingsScreen(
    onOpenRouterInfo: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenNetwork: () -> Unit,
    onLogout: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    exportMessage: ExportMessage? = null,
    onExport: (ExportAction, Uri, DateRange?) -> Unit = { _, _, _ -> },
    onOpenTools: (() -> Unit)? = null,
    monitoringSettings: (@Composable () -> Unit)? = null,
    rememberPassword: Boolean = false,
    onRememberPasswordChange: (Boolean) -> Unit = {},
    appearance: AppAppearance = AppAppearance(),
    onLanguageChange: (AppLanguage) -> Unit = {},
    onThemeChange: (AppTheme) -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxSize().pulseBackground().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 17.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text(
            text = stringResource(R.string.pulse_system), color = MaterialTheme.colorScheme.onBackground,
            fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.pulseIn().padding(vertical = 10.dp),
        )
        SystemCards(onOpenTools)
        NetisPanel {
            Column {
                SettingsLink(R.string.settings_router_info, Icons.Outlined.Router, onOpenRouterInfo)
                SettingsLink(R.string.settings_wifi, Icons.Outlined.Wifi, onOpenWifi)
                SettingsLink(R.string.settings_network, Icons.Outlined.Lan, onOpenNetwork)
                if (onOpenTools != null) SettingsLink(R.string.tools_title, Icons.Outlined.MonitorHeart, onOpenTools)
            }
        }
        Caption(stringResource(R.string.pe_settings))
        AppearanceSettings(appearance, onLanguageChange, onThemeChange)
        monitoringSettings?.invoke()
        NetisPanel {
            ListItem(
                modifier = Modifier.toggleable(rememberPassword, role = Role.Switch, onValueChange = onRememberPasswordChange),
                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                headlineContent = { Text(stringResource(R.string.login_remember)) },
                supportingContent = { Text(stringResource(R.string.settings_remember_password_hint)) },
                trailingContent = { Switch(checked = rememberPassword, onCheckedChange = null) },
            )
        }
        ExportSection(onExport = onExport, message = exportMessage)
        Button(
            onClick = { onLogout(false) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.logout))
        }
        OutlinedButton(
            onClick = { onLogout(true) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.settings_logout_forget), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun SettingsLink(label: Int, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.secondary) },
        headlineContent = { Text(stringResource(label)) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
    )
}
