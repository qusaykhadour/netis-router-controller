package com.qusay.netiscontroller.ui.screens.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.Feature
import com.qusay.netiscontroller.data.operations.Feature.*
import com.qusay.netiscontroller.data.operations.Fields
import com.qusay.netiscontroller.data.operations.PulseBaseline
import com.qusay.netiscontroller.data.operations.PulseLiveStore
import com.qusay.netiscontroller.data.operations.PulseResult
import com.qusay.netiscontroller.data.operations.filterPrefixes
import com.qusay.netiscontroller.data.operations.wirelessFields
import com.qusay.netiscontroller.data.router.WlanData
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.Mark
import com.qusay.netiscontroller.ui.screens.PulseLine
import com.qusay.netiscontroller.ui.screens.PulseRoutes
import com.qusay.netiscontroller.ui.screens.wifi.WifiGuestNetworks
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

@HiltViewModel
internal class PulseReader @Inject constructor(private val store: PulseLiveStore) : ViewModel() {
    private val messages = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val results = messages.asSharedFlow()
    val canApply get() = store.canApply
    suspend fun load(page: Feature) = store.load(page)
    fun apply(page: Feature, action: String, draft: Fields, baseline: PulseBaseline) = viewModelScope.async {
        val result = try { store.apply(page, action, draft, baseline) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { PulseResult.UNVERIFIED }
        messages.emit(
            when (result) {
                PulseResult.VERIFIED -> R.string.net_verified
                PulseResult.STALE -> R.string.net_stale
                PulseResult.BUSY -> R.string.net_busy
                PulseResult.UNVERIFIED -> R.string.net_unverified
                PulseResult.PARTIAL -> R.string.pe_partial
                PulseResult.PASSWORD_VERIFIED -> R.string.pe_password_verified
                PulseResult.PROTECTED -> R.string.pe_protected
            },
        )
        result
    }
}

internal val LocalPulseReader = staticCompositionLocalOf<PulseReader?> { null }
internal class PulseSubmission(val available: Boolean, val submit: (Feature, String, Fields) -> Unit)
internal val LocalPulseSubmission = staticCompositionLocalOf<PulseSubmission?> { null }

private class Entry(val page: Feature, val mark: Mark, val label: Int, val detail: Int? = null)
private val advanced = Entry(ADVANCED, Mark.Gear, R.string.pe_advanced)
private val guest = Entry(GUEST, Mark.Guest, R.string.pe_guest)
private val wireless = listOf(
    Entry(POWER, Mark.Speed, R.string.pe_power),
    Entry(WPS, Mark.Wifi, R.string.wifi_wps),
    Entry(EXTENDER, Mark.Router, R.string.pe_extender),
    advanced,
)
private val applications = listOf(
    Entry(PORT, Mark.Port, R.string.pe_port),
    Entry(DMZ, Mark.Router, R.string.pe_dmz),
    Entry(DDNS, Mark.Globe, R.string.pe_ddns),
    Entry(REMOTE, Mark.Network, R.string.pe_remote),
    Entry(IGMP, Mark.Multicast, R.string.pe_igmp),
    Entry(VPN, Mark.Shield, R.string.pe_vpn),
    Entry(IP, Mark.Ban, R.string.pe_control, R.string.tech_address_filters),
    Entry(IPTV, Mark.Tv, R.string.pe_iptv),
)
private val system = listOf(
    Entry(PASSWORD, Mark.Gear, R.string.pe_password),
    Entry(WATCHDOG, Mark.Network, R.string.pe_watch),
    Entry(SCHEDULE, Mark.Clock, R.string.pe_schedule),
    Entry(TIME, Mark.Clock, R.string.pe_time),
    Entry(RESET, Mark.Ban, R.string.pe_reset),
    Entry(REBOOT, Mark.Restart, R.string.tools_reboot),
    Entry(FIRMWARE, Mark.Router, R.string.pe_upgrade),
    Entry(BACKUP, Mark.System, R.string.pe_backup_restore),
    Entry(LOG, Mark.Apps, R.string.pe_log),
    Entry(DIAGNOSTIC, Mark.Speed, R.string.tools_diagnostics, R.string.tools_diagnostic_methods),
)

internal fun pulseEntryHeading(page: Feature): Int? =
    (applications + system + wireless)
        .firstOrNull { it.page == page || (it.page == IP && page in filterPrefixes) }
        ?.label

@Composable
internal fun ApplicationCards(open: (String) -> Unit) {
    EditorAccordion(applications) { i, page ->
        if (page == VPN) Glass(i, horizontalPadding = 0.dp) {
            PulseLine(Mark.Speed, stringResource(R.string.pulse_limits), stringResource(R.string.qos_label)) { open(PulseRoutes.QOS) }
        }
    }
    Glass(7, horizontalPadding = 0.dp) {
        PulseLine(Mark.Clock, stringResource(R.string.usage)) { open(AppRoutes.USAGE) }
    }
}

@Composable
internal fun SystemCards(openTools: (() -> Unit)? = null, openReboot: (() -> Unit)? = null) {
    EditorAccordion(system, openTools = openTools, openReboot = openReboot)
}

@Composable
private fun EditorAccordion(
    entries: List<Entry>,
    openTools: (() -> Unit)? = null,
    openReboot: (() -> Unit)? = null,
    beforeCard: @Composable (Int, Feature) -> Unit = { _, _ -> },
) {
    var selected by remember { mutableStateOf<Feature?>(null) }
    entries.forEachIndexed { i, entry ->
        beforeCard(i, entry.page)
        EditorCard(
            entry,
            i,
            expanded = selected == entry.page,
            toggle = { selected = if (selected == entry.page) null else entry.page },
            openTools = openTools,
            openReboot = openReboot,
        )
    }
}

@Composable
internal fun WirelessCards(wlan: WlanData?, guestOnly: Boolean = false) {
    if (guestOnly) WifiGuestNetworks(wlan)
    (if (guestOnly) listOf(guest) else wireless).forEachIndexed { i, entry ->
        key(entry.page) {
            var expanded by remember { mutableStateOf(guestOnly) }
            EditorCard(entry, i, expanded, { expanded = !expanded }, wlan)
        }
    }
}

@Composable
private fun EditorCard(
    entry: Entry,
    order: Int,
    expanded: Boolean,
    toggle: () -> Unit,
    wlan: WlanData? = null,
    openTools: (() -> Unit)? = null,
    openReboot: (() -> Unit)? = null,
) {
    PulseCard(order, entry.mark, entry.label, entry.detail?.let { stringResource(it) }, expanded, toggle) {
        var page by remember { mutableStateOf(entry.page) }
        if (entry.page == IP) {
            val types = listOf(IP, MAC, DNS, IPV6)
            Choice(R.string.pe_filter, stringArrayResource(R.array.pe_filter_types).toList(), types.indexOf(page)) { page = types[it] }
        }
        key(page) {
            val seed = wirelessFields(page, wlan)
            if (page == REBOOT || page == DIAGNOSTIC) {
                if (page == REBOOT) Hint(R.string.tools_reboot_warning, true)
                val open = if (page == REBOOT) openReboot else openTools
                if (open != null) Button(onClick = open, modifier = Modifier.fillMaxWidth()) { Text(stringResource(entry.label)) }
            } else {
                EditorBody(page, seed)
            }
        }
    }
}

@Composable
internal fun EditorLoadBar(
    loaded: Boolean,
    loading: Boolean,
    failed: Boolean,
    isLog: Boolean,
    canRead: Boolean,
    onRead: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(if (loaded) R.string.pe_loaded else R.string.pe_unloaded),
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (loading) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            TextButton(enabled = canRead, onClick = onRead) {
                Text(stringResource(if (isLog) R.string.dashboard_refresh else R.string.pe_read))
            }
        }
    }
    if (failed) Hint(R.string.net_missing, true)
    else if (!isLog) Hint(R.string.pe_read_hint)
}

@Composable
private fun EditorBody(page: Feature, seed: Fields) {
    val reader = LocalPulseReader.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf<PulseBaseline?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    if (page.readApp != null || page == PASSWORD) {
        EditorLoadBar(
            loaded = loaded != null,
            loading = loading,
            failed = failed,
            isLog = page == LOG,
            canRead = reader != null,
            onRead = {
                loading = true
                scope.launch {
                    try {
                        val result = reader?.load(page)
                        failed = result == null
                        loaded = result
                    } finally {
                        loading = false
                    }
                }
            },
        )
    }
    LaunchedEffect(reader, page) {
        if (reader != null && (page.readApp != null || page == PASSWORD) && loaded == null && !loading) {
            loading = true
            try { loaded = reader.load(page); failed = loaded == null } finally { loading = false }
        }
    }
    val submission = PulseSubmission(loaded != null && !loading && reader?.canApply == true) { feature, action, fields ->
        val baseline = loaded
        if (baseline != null && reader != null && !loading) {
            loading = true
            val request = reader.apply(feature, action, fields, baseline)
            scope.launch {
                try {
                    when (request.await()) {
                        PulseResult.VERIFIED, PulseResult.STALE, PulseResult.UNVERIFIED, PulseResult.PARTIAL -> loaded = reader.load(page)
                        else -> Unit
                    }
                    failed = loaded == null
                } finally {
                    loading = false
                }
            }
        }
    }
    CompositionLocalProvider(LocalPulseSubmission provides submission) {
        key(loaded, if (loaded == null) seed else null) {
            val form = remember {
                val initial = loaded?.state?.values ?: seed
                EditorDraft(page, initial)
            }
            val rows = loaded?.state?.rows.orEmpty()
            when (page) {
                POWER, GUEST, WPS, EXTENDER, ADVANCED, WIFI_SCHEDULE -> form.WirelessForm()
                PORT, IP, DNS, MAC, IPV6, SCHEDULE -> form.RuleTable(rows, loaded?.state?.hasRows == true)
                DMZ, DDNS, REMOTE, IGMP, IPTV, VPN -> form.ApplicationForm()
                else -> form.SystemForm(rows, loaded?.state?.hasRows == true)
            }
        }
    }
}

@Preview(name = "Editor Load Bar EN Light", locale = "en", showBackground = true)
@Composable
private fun EditorLoadBarPreviewEn() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        NetisRouterTheme(darkTheme = false, isRtl = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp)) {
                    EditorLoadBar(loaded = true, loading = false, failed = false, isLog = false, canRead = true, onRead = {})
                }
            }
        }
    }
}

@Preview(name = "Editor Load Bar AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun EditorLoadBarPreviewAr() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NetisRouterTheme(darkTheme = true, isRtl = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp)) {
                    EditorLoadBar(loaded = false, loading = false, failed = false, isLog = false, canRead = true, onRead = {})
                }
            }
        }
    }
}
