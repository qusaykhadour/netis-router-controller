package com.qusay.netiscontroller.ui.screens.settings

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.usage.DateRange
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
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineMedium,
        )
        OutlinedButton(onClick = onOpenRouterInfo, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_router_info))
        }
        OutlinedButton(onClick = onOpenWifi, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_wifi))
        }
        OutlinedButton(onClick = onOpenNetwork, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_network))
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
            Text(stringResource(R.string.settings_logout_forget))
        }
    }
}
