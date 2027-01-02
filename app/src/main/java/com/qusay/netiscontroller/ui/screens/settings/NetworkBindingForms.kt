package com.qusay.netiscontroller.ui.screens.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.Binding
import com.qusay.netiscontroller.data.operations.BindingAction
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.domain.blocking.MacFilterInspector
import com.qusay.netiscontroller.domain.blocking.MacFilterMode
import com.qusay.netiscontroller.ui.theme.NetisRouterTheme

@Composable
internal fun BindingEditor(actions: EditorActions, filter: FilterData?) {
    val book = actions.before.book
    if (book == null || book.count != book.rows.size) { Hint(R.string.net_missing, true); return }
    val enabled = when (book.enabled) {
        true -> stringResource(R.string.value_enabled); false -> stringResource(R.string.value_disabled); null -> "—"
    }
    Text("$enabled · ${book.rows.size}\n${book.start} – ${book.end}")
    Hint(R.string.net_binding_hint)
    var editing by remember { mutableStateOf<Binding?>(null) }
    var deleting by remember { mutableStateOf<Binding?>(null) }
    var clear by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf<Pair<Binding, Boolean>?>(null) }
    val active = editing
    if (active != null) {
        Field(R.string.net_name, active.name, max = 31) { editing = active.copy(name = it) }
        Field(R.string.ip_address, active.ip, max = 15) { editing = active.copy(ip = it) }
        Field(R.string.mac_address, active.mac, max = 17) { editing = active.copy(mac = it) }
        actions.Apply(
            "${active.name}\n${active.ip}\n${active.mac}",
            if (active.id == null) R.string.net_add else R.string.net_edit,
            R.string.net_binding_error,
        ) { book.plan(if (active.id == null) BindingAction.ADD else BindingAction.EDIT, active) }
        TextButton(onClick = { editing = null }) { Text(stringResource(R.string.net_cancel)) }
        return
    }
    OutlinedButton(onClick = { editing = Binding(null, "", "", "") }, enabled = !actions.busy) { Text(stringResource(R.string.net_add)) }
    if (book.rows.isEmpty()) Hint(R.string.net_empty)
    val blacklist = MacFilterInspector.mode(filter) == MacFilterMode.BLACKLIST
    if (!blacklist && book.rows.isNotEmpty()) Hint(R.string.net_blacklist_only)
    val idCounts = remember(book) { book.rows.groupingBy { it.id }.eachCount() }
    book.rows.forEach { row ->
        val identified = row.id != null && row.id >= 0 && idCounts[row.id] == 1
        val blocked = MacFilterInspector.isBlocked(row.mac, filter)
        BindingListItem(
            row = row,
            identified = identified,
            blocked = blocked,
            blacklistEnabled = blacklist,
            busy = actions.busy,
            onEdit = { editing = row },
            onDelete = { deleting = row },
            onToggleBlock = { blocking = row to !blocked },
        )
    }
    if (book.rows.isNotEmpty()) TextButton(onClick = { clear = true }, enabled = !actions.busy) {
        Text(stringResource(R.string.net_clear), color = MaterialTheme.colorScheme.error)
    }
    deleting?.let { row ->
        val plan = runCatching { book.plan(BindingAction.DELETE, row) }.getOrNull()
        ReviewDialog(
            R.string.net_delete,
            "${row.ip}\n${row.mac}",
            R.string.net_delete_warning,
            actions.writable && plan != null && !actions.busy,
            { deleting = null },
        ) { deleting = null; plan?.let(actions.apply) }
    }
    if (clear) ReviewDialog(
        R.string.net_clear,
        stringResource(R.string.net_total, book.rows.size),
        R.string.net_delete_warning,
        actions.writable && !actions.busy,
        { clear = false },
    ) { clear = false; actions.apply(book.plan(BindingAction.CLEAR, confirmed = true)) }
    blocking?.let { (row, deny) ->
        ReviewDialog(
            if (deny) R.string.net_block else R.string.net_unblock,
            "${row.ip}\n${row.mac}",
            R.string.net_binding_hint,
            actions.blockable && blacklist && !actions.busy,
            { blocking = null },
        ) { blocking = null; actions.block(row, deny) }
    }
}

@Composable
internal fun BindingListItem(
    row: Binding,
    identified: Boolean,
    blocked: Boolean,
    blacklistEnabled: Boolean,
    busy: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleBlock: () -> Unit,
) {
    HorizontalDivider()
    Text(row.name.ifBlank { row.ip }, fontWeight = FontWeight.SemiBold)
    Text("${row.ip}\n${row.mac}", style = MaterialTheme.typography.bodyMedium)
    if (!identified) Hint(R.string.net_no_id, true)
    Row {
        TextButton(onClick = onEdit, enabled = identified && !busy) { Text(stringResource(R.string.net_edit)) }
        TextButton(onClick = onDelete, enabled = identified && !busy) { Text(stringResource(R.string.net_delete)) }
    }
    OutlinedButton(onClick = onToggleBlock, enabled = blacklistEnabled && !busy) {
        Text(stringResource(if (blocked) R.string.net_unblock else R.string.net_block))
    }
}

@Preview(name = "Network Binding EN Light", locale = "en", showBackground = true)
@Composable
private fun NetworkBindingPreviewEn() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        NetisRouterTheme(darkTheme = false, isRtl = false) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BindingListItem(
                        row = Binding(1, "Living Room TV", "192.168.1.24", "AA:BB:CC:DD:EE:01"),
                        identified = true,
                        blocked = false,
                        blacklistEnabled = true,
                        busy = false,
                        onEdit = {},
                        onDelete = {},
                        onToggleBlock = {},
                    )
                }
            }
        }
    }
}

@Preview(name = "Network Binding AR Dark", locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun NetworkBindingPreviewAr() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        NetisRouterTheme(darkTheme = true, isRtl = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BindingListItem(
                        row = Binding(1, "Living Room TV", "192.168.1.24", "AA:BB:CC:DD:EE:01"),
                        identified = true,
                        blocked = true,
                        blacklistEnabled = true,
                        busy = false,
                        onEdit = {},
                        onDelete = {},
                        onToggleBlock = {},
                    )
                }
            }
        }
    }
}
