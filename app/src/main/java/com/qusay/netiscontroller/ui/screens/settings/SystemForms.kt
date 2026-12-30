package com.qusay.netiscontroller.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.*
import com.qusay.netiscontroller.data.operations.Feature.*

@Composable internal fun EditorDraft.SystemForm(rows: List<Fields>, read: Boolean) {
    when (page) {
        PASSWORD -> {
            Input("password", R.string.pe_new, 63, secret = true)
            Input("confirm", R.string.pe_confirm, 63, secret = true)
            Hint(R.string.pe_secret)
            ApplyButton()
        }
        WATCHDOG -> {
            SwitchFor("pingWdogEnable", R.string.pe_enabled)
            Input("pingWdogIp", R.string.tools_target)
            Input("pingWdogInterval", R.string.pe_period, 3, true)
            Input("pingWdogDelay", R.string.pe_delay, 3, true)
            Input("pingWdogLost", R.string.pe_loss, 3, true)
            ApplyButton()
        }
        TIME -> {
            values["time_now"]?.let { Caption(it) }
            SwitchFor("ntpEnabled", R.string.pe_ntp)
            if (on("ntpEnabled")) {
                val labels = stringArrayResource(R.array.pe_zone_locations).mapIndexed { i, name ->
                    val offset = i - 12
                    val signedOffset = (if (offset >= 0) "+" else "−") + kotlin.math.abs(offset).toString().padStart(2, '0')
                    stringResource(R.string.tech_time_zone, signedOffset, name)
                }
                Select("gmt", R.string.pe_zone, labels, (-12..12).map { it.toString() })
                Text(stringResource(R.string.label_detail_value, stringResource(R.string.label_ntp_server), values["ntpServIp"] ?: "—"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (get("ntpEnabled") == "0") {
                val labels = stringArrayResource(R.array.pe_date)
                listOf("date", "date2", "date3", "time", "time2", "time3").forEachIndexed { i, k ->
                    Field(labels[i], get(k), number = true, max = if (i == 0) 4 else 2) { set(k, it) }
                }
            }
            ApplyButton()
        }
        RESET, BACKUP -> Hint(R.string.pe_unsupported, true)
        FIRMWARE -> {
            Text(stringResource(R.string.label_detail_value, stringResource(R.string.pe_current), values["curr_ver"] ?: "—"))
            Text(stringResource(R.string.label_detail_value, stringResource(R.string.pe_latest), values["new_ver"] ?: "—"))
            Hint(R.string.pe_unsupported)
        }
        LOG -> {
            Hint(R.string.pe_log_hint)
            if (read && rows.isEmpty()) Hint(R.string.pe_log_empty)
            if (rows.isNotEmpty()) LogRows(rows)
            if (read && rows.isNotEmpty()) ApplyButton(R.string.pe_clear, "del_all")
        }
        else -> Unit
    }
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
        Text(stringResource(R.string.value_page_number, page + 1, last + 1))
        TextButton(onClick = { page++ }, enabled = page < last) { Text(stringResource(R.string.pe_next)) }
    }
}
