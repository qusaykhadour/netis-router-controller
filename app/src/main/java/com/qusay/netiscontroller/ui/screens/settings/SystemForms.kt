package com.qusay.netiscontroller.ui.screens.settings

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.*
import com.qusay.netiscontroller.data.operations.Feature.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun EditorDraft.SystemForm(rows: List<Fields>, read: Boolean) {
    when (page) {
        PASSWORD -> {
            Input("password", R.string.pe_new, 63, secret = true)
            Input("confirm", R.string.pe_confirm, 63, secret = true)
            Hint(R.string.pe_secret)
            PreviewButton()
        }
        WATCHDOG -> {
            SwitchFor("pingWdogEnable", R.string.pe_enabled)
            Input("pingWdogIp", R.string.tools_target)
            Input("pingWdogInterval", R.string.pe_period, 3, true)
            Input("pingWdogDelay", R.string.pe_delay, 3, true)
            Input("pingWdogLost", R.string.pe_loss, 3, true)
            PreviewButton()
        }
        TIME -> {
            values["time_now"]?.let { Caption(it) }
            SwitchFor("ntpEnabled", R.string.pe_ntp)
            if (on("ntpEnabled")) {
                val labels = zoneNames.mapIndexed { i, name ->
                    val offset = i - 12
                    "GMT${if (offset >= 0) "+" else "−"}${kotlin.math.abs(offset).toString().padStart(2, '0')} · $name"
                }
                Select("gmt", R.string.pe_zone, labels, (-12..12).map { it.toString() })
                Text("NTP · ${values["ntpServIp"] ?: "—"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val labels = stringArrayResource(R.array.pe_date)
                listOf("date", "date2", "date3", "time", "time2", "time3").forEachIndexed { i, k ->
                    Field(labels[i], get(k), number = true, max = if (i == 0) 4 else 2) { set(k, it) }
                }
            }
            PreviewButton()
        }
        RESET -> { Hint(R.string.pe_erase, true); PreviewButton(R.string.pe_reset) }
        REBOOT -> { Hint(R.string.tools_reboot_warning, true); PreviewButton(R.string.tools_reboot) }
        FIRMWARE -> {
            Text("${stringResource(R.string.pe_current)} · ${values["curr_ver"] ?: "—"}")
            Text("${stringResource(R.string.pe_latest)} · ${values["new_ver"] ?: "—"}")
            Caption(stringResource(R.string.pe_manual))
            FileName(".bin"); PreviewButton(R.string.pe_manual, "manual")
            HorizontalDivider()
            SelectArray("autoUpdate", R.string.pe_auto, R.array.pe_updates)
            PreviewButton(); PreviewButton(R.string.pe_check, "check")
            if (!get("new_ver").isBlank() && get("new_ver") != get("curr_ver")) PreviewButton(R.string.pe_online, "online")
        }
        BACKUP -> {
            PreviewButton(R.string.pe_backup, "backup")
            HorizontalDivider(); Caption(stringResource(R.string.pe_restore))
            FileName(".dat"); PreviewButton(R.string.pe_restore, "restore")
        }
        LOG -> {
            Hint(R.string.pe_log_hint)
            if (read && rows.isEmpty()) Hint(R.string.pe_log_empty)
            if (rows.isNotEmpty()) LogRows(rows)
            PreviewButton(R.string.pe_clear, "del_all")
        }
        DIAGNOSTIC -> {
            Select("type", R.string.tools_test, listOf("Ping", "Traceroute"), listOf("1", "2"))
            Input("IpAddr", R.string.tools_target, 31)
            PreviewButton(R.string.tools_start, "start"); PreviewButton(R.string.tools_stop, "stop")
        }
        else -> Unit
    }
}

/** Only request a display label. Never open a stream, persist the URI or take a durable permission. */
@Composable private fun EditorDraft.FileName(extension: String) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            set("file", "")
            val name = withContext(Dispatchers.IO) {
                try {
                    if (uri.scheme != "content") null else resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
                    }
                } catch (_: RuntimeException) { null }
            }
            failed = name == null || name.length > 255 || !name.endsWith(extension, true) || name.any { it.isISOControl() || it in "\\/" }
            if (!failed) set("file", name.orEmpty())
            busy = false
        }
    }
    TextButton(onClick = { picker.launch("*/*") }, enabled = !busy) { Text(stringResource(R.string.pe_file, extension)) }
    if (failed) Hint(R.string.net_invalid, true)
    if (get("file").isNotEmpty()) Text(get("file"))
    Hint(R.string.pe_metadata)
}

@Composable private fun LogRows(rows: List<Fields>) {
    var page by remember { mutableIntStateOf(0) }
    val last = rows.lastIndex / 10
    rows.drop(page * 10).take(10).forEach { row ->
        Text("${row["id"] ?: "—"} · ${row["time"] ?: "—"}", color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr))
        Text(row["msg"] ?: "—", style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrLtr))
        HorizontalDivider()
    }
    if (last > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { page-- }, enabled = page > 0) { Text(stringResource(R.string.pe_previous)) }
        Text("${page + 1} / ${last + 1}")
        TextButton(onClick = { page++ }, enabled = page < last) { Text(stringResource(R.string.pe_next)) }
    }
}
