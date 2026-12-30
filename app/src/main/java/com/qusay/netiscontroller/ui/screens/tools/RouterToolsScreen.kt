package com.qusay.netiscontroller.ui.screens.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.DiagnosticLine
import com.qusay.netiscontroller.data.operations.DiagnosticMode
import com.qusay.netiscontroller.data.operations.LatencyBand
import com.qusay.netiscontroller.data.operations.validDiagnosticTarget
import com.qusay.netiscontroller.ui.components.InfoCard
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.components.PulseHeroCard
import com.qusay.netiscontroller.ui.components.PulseHeroGutter
import com.qusay.netiscontroller.ui.components.ScreenHeader
import com.qusay.netiscontroller.ui.components.StatusBanner
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.components.pulseGlassSurface
import com.qusay.netiscontroller.ui.screens.PulseScrollBottomPadding
import com.qusay.netiscontroller.ui.screens.pulseBackground
import com.qusay.netiscontroller.ui.screens.pulseVerticalScroll
import com.qusay.netiscontroller.ui.theme.latencyCautionAccent
import com.qusay.netiscontroller.ui.theme.successAccent

@Composable
internal fun RouterToolsScreen(onBack: () -> Unit, confirmRebootOnEntry: Boolean = false, viewModel: RouterToolsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RouterToolsContent(state, onBack, viewModel::start, viewModel::stop, viewModel::reboot, viewModel::clear, confirmRebootOnEntry)
}

@Composable
internal fun RouterToolsContent(
    state: RouterToolsState,
    onBack: () -> Unit,
    onStart: (String, DiagnosticMode) -> Unit,
    onStop: () -> Unit,
    onReboot: () -> Unit,
    onClear: () -> Unit,
    confirmRebootOnEntry: Boolean = false,
) {
    var mode by rememberSaveable { mutableStateOf(DiagnosticMode.Ping) }
    var input by rememberSaveable { mutableStateOf("") }
    // Never restore a destructive confirmation after an Activity/process recreation.
    var confirm by remember { mutableStateOf(confirmRebootOnEntry) }
    val target = validDiagnosticTarget(input)
    val canStart = state.canWrite && !state.busy && !state.diagnosticActive
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier.fillMaxSize().pulseBackground().imePadding().pulseVerticalScroll()
            .padding(start = PulseHeroGutter, end = PulseHeroGutter, top = 22.dp, bottom = PulseScrollBottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        ScreenHeader(stringResource(R.string.tools_title), onBack)
        PulseHeroCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.MonitorHeart, null, tint = colors.primary)
                Text(stringResource(R.string.tools_diagnostics), color = colors.onSurface, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.tools_intro), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            InfoCard(stringResource(R.string.tools_test)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    // Keep the primary choice at the logical start, which is right in Arabic.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start)) {
                        listOf(DiagnosticMode.Ping, DiagnosticMode.Tracert).forEach { item ->
                            FilterChip(
                                selected = item == mode,
                                onClick = { mode = item },
                                enabled = !state.busy && !state.diagnosticActive,
                                label = { Text(stringResource(if (item == DiagnosticMode.Ping) R.string.tools_ping else R.string.tools_traceroute)) },
                                leadingIcon = if (item == mode) { { Icon(Icons.Default.Check, null) } } else null,
                                modifier = Modifier.testTag(if (item == DiagnosticMode.Ping) "tools-ping" else "tools-tracert"),
                            )
                        }
                    }
                    OutlinedTextField(
                        input, { input = it.take(31) },
                         modifier = Modifier.fillMaxWidth().testTag("tools-target").bringFocusedInputIntoView(),
                        label = { Text(stringResource(R.string.tools_target)) },
                        singleLine = true, isError = input.isNotBlank() && target == null,
                        shape = MaterialTheme.shapes.medium,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                        enabled = !state.busy && !state.diagnosticActive,
                        supportingText = if (input.isNotBlank() && target == null) {
                            { Text(stringResource(R.string.tools_invalid_target)) }
                        } else null,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start)) {
                        Button(
                            onClick = { target?.let { onStart(it, mode) } },
                            enabled = canStart && target != null,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tools-start"),
                        ) { Text(stringResource(R.string.tools_start)) }
                        OutlinedButton(
                            onClick = onStop, enabled = state.canWrite && state.diagnosticActive && !state.busy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tools-stop"),
                        ) { Text(stringResource(R.string.tools_stop)) }
                    }
                    if (state.diagnosticActive || state.polls > 0) {
                        Text(stringResource(R.string.tools_reads, state.polls), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            InfoCard(stringResource(R.string.tools_results)) {
                state.lines.lastOrNull { it.latencyMs != null }?.let { LatencyCard(it) }
                if (state.lines.isEmpty()) {
                    Text(stringResource(R.string.tools_no_output), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium)
                } else {
                    SelectionContainer {
                        Column(Modifier.padding(top = 12.dp)) {
                            state.lines.forEachIndexed { index, line ->
                                if (index != 0) HorizontalDivider(color = colors.outlineVariant)
                                Text(
                                    "%02d  %s".format(index + 1, line.text),
                                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                                )
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = { clipboard.setText(AnnotatedString(state.lines.joinToString("\n") { it.text })) },
                        enabled = state.lines.isNotEmpty(), modifier = Modifier.testTag("tools-copy"),
                    ) { Text(stringResource(R.string.tools_copy)) }
                    TextButton(
                        onClick = onClear, enabled = state.lines.isNotEmpty() && !state.diagnosticActive,
                        modifier = Modifier.testTag("tools-clear"),
                    ) { Text(stringResource(R.string.tools_clear)) }
                }
            }

            InfoCard(stringResource(R.string.tools_reboot), icon = Icons.Outlined.RestartAlt) {
                Text(stringResource(R.string.tools_reboot_summary), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
                state.rebootSeconds?.let { seconds ->
                    Text(
                        if (seconds > 0) stringResource(R.string.tools_countdown, seconds) else stringResource(R.string.tools_reconnect),
                        Modifier.testTag("tools-reboot-countdown"), style = MaterialTheme.typography.labelLarge,
                    )
                    if (seconds > 0) LinearProgressIndicator(progress = { (90 - seconds) / 90f }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
                OutlinedButton(
                    onClick = { confirm = true }, enabled = !state.busy && !state.diagnosticActive,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("tools-reboot-review"),
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                ) { Text(stringResource(R.string.tools_reboot_review)) }
            }
            state.message?.let { message ->
                val label = when (message) {
                    ToolsMessage.Complete -> R.string.tools_complete
                    ToolsMessage.Stopped -> R.string.tools_stopped
                    ToolsMessage.RebootVerified -> R.string.tools_reboot_verified
                    ToolsMessage.Unverified -> R.string.tools_unverified
                    ToolsMessage.Busy -> R.string.tools_busy
                    ToolsMessage.Disabled -> null
                }
                if (label != null) {
                    StatusBanner(stringResource(label), informational = message in setOf(ToolsMessage.Complete, ToolsMessage.Stopped, ToolsMessage.RebootVerified))
                }
            }
        }
    }
    if (confirm) {
        PulseGlassDialog(
            onDismissRequest = { confirm = false },
            icon = { Icon(Icons.Outlined.RestartAlt, null, tint = colors.error) },
            title = { Text(stringResource(R.string.tools_reboot_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.tools_reboot_warning), Modifier.testTag("tools-reboot-warning"))
                    if (!state.canWrite) Text(stringResource(R.string.tools_locked), color = colors.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(
                    onClick = { confirm = false; onReboot() }, enabled = state.canWrite && !state.busy && !state.diagnosticActive,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
                    modifier = Modifier.testTag("tools-reboot-confirm"),
                ) { Text(stringResource(R.string.tools_reboot_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }, modifier = Modifier.testTag("tools-reboot-cancel")) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun LatencyCard(line: DiagnosticLine) {
    val value = line.latencyMs ?: return
    val (color, label) = when (line.band) {
        LatencyBand.Good -> successAccent to R.string.tools_latency_good
        LatencyBand.Fair -> latencyCautionAccent to R.string.tools_latency_fair
        LatencyBand.High -> MaterialTheme.colorScheme.error to R.string.tools_latency_high
        null -> return
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).testTag("tools-latency")
        .pulseGlassSurface(20.dp).padding(14.dp)) {
        Text(stringResource(R.string.tools_latency), style = MaterialTheme.typography.labelLarge)
        Text(stringResource(R.string.tools_latency_ms, value), color = color, style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(label), color = color, style = MaterialTheme.typography.bodyMedium)
    }
}
