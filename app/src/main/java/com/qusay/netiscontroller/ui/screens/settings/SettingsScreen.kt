package com.qusay.netiscontroller.ui.screens.settings

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.pulseBackground
import com.qusay.netiscontroller.ui.screens.pulseIn
import com.qusay.netiscontroller.ui.screens.pulseVerticalScroll
import com.qusay.netiscontroller.domain.usage.DateRange
import com.qusay.netiscontroller.BuildConfig
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.ui.components.AppearanceSettings
import com.qusay.netiscontroller.ui.components.DeveloperSocialRows
import com.qusay.netiscontroller.ui.components.NetisPanel
import com.qusay.netiscontroller.ui.components.PulsePressIndication
import com.qusay.netiscontroller.ui.components.PulseSettingsRow
import com.qusay.netiscontroller.ui.screens.export.ExportAction
import com.qusay.netiscontroller.ui.screens.export.ExportMessage
import com.qusay.netiscontroller.ui.screens.export.ExportSection

@Composable
fun SettingsScreen(
    onOpenRouterInfo: () -> Unit,
    onLogout: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    exportMessage: ExportMessage? = null,
    onExport: (ExportAction, Uri, DateRange?) -> Unit = { _, _, _ -> },
    onOpenTools: (() -> Unit)? = null,
    monitoringSettings: (@Composable () -> Unit)? = null,
    appearance: AppAppearance = AppAppearance(),
    onLanguageChange: (AppLanguage) -> Unit = {},
    onThemeChange: (AppTheme) -> Unit = {},
    onOpenReboot: (() -> Unit)? = null,
    appUpdates: (@Composable () -> Unit)? = null,
    exportSection: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().pulseBackground().pulseVerticalScroll()
            .padding(start = 17.dp, end = 17.dp, top = 22.dp, bottom = PulseScrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text(
            text = stringResource(R.string.pulse_system), color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        )
        NetisPanel {
            Column {
                if (onOpenTools != null) SettingsLink(R.string.tools_title, Icons.Outlined.MonitorHeart, onOpenTools)
                SettingsLink(R.string.settings_router_info, Icons.Outlined.Router, onOpenRouterInfo)
            }
        }
        SystemCards(openTools = onOpenTools, openReboot = onOpenReboot)
        Caption(stringResource(R.string.pe_settings))
        AppearanceSettings(appearance, onLanguageChange, onThemeChange)
        monitoringSettings?.invoke()
        if (exportSection != null) exportSection() else ExportSection(onExport = onExport, message = exportMessage)
        AboutAppCard(appUpdates)
        Button(
            onClick = { onLogout(false) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.logout))
        }
    }
}

@Composable
private fun AboutAppCard(appUpdates: (@Composable () -> Unit)?) {
    NetisPanel {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.settings_about),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            DeveloperSocialRows()
            appUpdates?.invoke()
        }
    }
}

@Composable
private fun SettingsLink(label: Int, icon: ImageVector, onClick: () -> Unit) {
    PulseSettingsRow(
        title = stringResource(label),
        modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() },
            indication = PulsePressIndication, role = Role.Button, onClick = onClick),
        leading = { Icon(icon, null, tint = MaterialTheme.colorScheme.secondary) },
        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
    )
}
