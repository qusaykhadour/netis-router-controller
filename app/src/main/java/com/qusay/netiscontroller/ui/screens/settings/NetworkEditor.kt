package com.qusay.netiscontroller.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.*
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.domain.model.RouterRepositoryState
import com.qusay.netiscontroller.ui.components.PulseDropdownPopup
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.components.PulsePopupOption
import com.qusay.netiscontroller.ui.components.PulsePressIndication
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.components.pulseGlassPaint
import com.qusay.netiscontroller.ui.screens.*

private enum class Panel(val icon: Mark, val label: Int) {
    WAN(Mark.Globe, R.string.pulse_wan), LAN(Mark.Lan, R.string.net_lan),
    BINDINGS(Mark.Clients, R.string.net_bindings), MODE(Mark.Router, R.string.net_mode),
    STATUS(Mark.Clock, R.string.net_status),
}

@Composable
internal fun NetworkEditor(state: RouterRepositoryState, route: String, open: (String) -> Unit,
                           vm: NetworkEditorViewModel = hiltViewModel()) {
    val editor by vm.state.collectAsStateWithLifecycle()
    val connected = state.connection == ConnectionStatus.CONNECTED
    LaunchedEffect(connected) { if (connected) vm.refresh() }
    val snapshot = editor.baseline.takeIf { connected }
    var selected by remember(route) { mutableStateOf(when (route) {
        PulseRoutes.WAN -> Panel.WAN
        PulseRoutes.LAN -> Panel.LAN
        else -> null
    }) }
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().pulseBackground().imePadding().pulseVerticalScroll()
        .padding(start = 17.dp, end = 17.dp, top = 22.dp, bottom = PulseScrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth().pulseIn(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (route == PulseRoutes.NETWORK) R.string.pulse_network else R.string.net_config),
                Modifier.weight(1f), color = c.onBackground, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            if (editor.busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            else TextButton(onClick = vm::refresh, enabled = connected) { Text(stringResource(R.string.net_reload)) }
        }
        if (snapshot == null && !editor.busy) Hint(R.string.net_missing, true)
        editor.result?.let {
            Hint(when (it) {
                NetworkResult.LOCKED -> R.string.net_locked
                NetworkResult.STALE -> R.string.net_stale
                NetworkResult.BUSY -> R.string.net_busy
                NetworkResult.UNVERIFIED -> R.string.net_unverified
                NetworkResult.RECONNECT -> R.string.net_reconnect
                NetworkResult.VERIFIED -> R.string.net_verified
            }, it != NetworkResult.VERIFIED)
        }
        if (route == PulseRoutes.NETWORK) Glass(0, horizontalPadding = 0.dp) {
            PulseLine(Mark.Guest, stringResource(R.string.wifi_guest_networks)) { open(PulseRoutes.GUEST) }
        }
        Panel.values().forEach { panel ->
            val summary = when (panel) {
                Panel.WAN -> WanKind.from(snapshot?.config.orEmpty())?.let { stringArrayResource(R.array.net_wan_types)[it.ordinal] }
                Panel.LAN -> snapshot?.config?.get("lanIpAddr") ?: state.wanLan?.lanIpAddr
                Panel.BINDINGS -> snapshot?.book?.count?.toString()
                Panel.MODE -> when (snapshot?.mode?.get("opMode")) {
                    "0" -> stringArrayResource(R.array.net_modes)[0]
                    "2" -> stringArrayResource(R.array.net_modes)[2]
                    "1" -> stringResource(R.string.net_ap_or_extender)
                    else -> null
                }
                Panel.STATUS -> null
            }
            PulseCard(panel.ordinal + 1, panel.icon, panel.label, summary, selected == panel,
                { selected = if (selected == panel) null else panel }) {
                if (panel == Panel.STATUS) NetworkStatus(state)
                else if (snapshot == null) Hint(R.string.net_missing)
                else key(snapshot) {
                    val actions = EditorActions(snapshot, vm.canWrite, vm.canBlock, editor.busy,
                        { vm.apply(snapshot, it) }, { row, deny -> vm.block(snapshot, row, deny) })
                    when (panel) {
                        Panel.WAN -> WanEditor(actions)
                        Panel.LAN -> LanEditor(actions) { selected = Panel.BINDINGS }
                        Panel.MODE -> ModeEditor(actions)
                        Panel.BINDINGS -> BindingEditor(actions, state.filter)
                        Panel.STATUS -> Unit
                    }
                }
            }
        }
    }
}

@Composable
internal fun PulseCard(order: Int, icon: Mark, label: Int, summary: String?, expanded: Boolean,
                       toggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Glass(order, horizontalPadding = 0.dp) {
        val angle by animateFloatAsState(if (expanded) 180f else 0f, tween(240), label = "disclosure")
        val description = stringResource(if (expanded) R.string.net_expanded else R.string.net_collapsed)
        Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).semantics { stateDescription = description }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = PulsePressIndication,
                role = Role.Button, onClick = toggle).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(37.dp).background(c.primary.copy(alpha = .12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center) { Glyph(icon) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(label), color = c.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                if (!summary.isNullOrBlank()) Text(summary, color = c.onSurfaceVariant, fontSize = 13.sp)
            }
            Icon(Icons.Default.KeyboardArrowDown, null, Modifier.rotate(angle), tint = c.primary)
        }
        AnimatedVisibility(visible = expanded, enter = expandVertically(tween(270)) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(210)) + fadeOut(tween(120))) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                HorizontalDivider()
                content()
            }
        }
    }
}

@Composable
internal fun Glass(order: Int, horizontalPadding: androidx.compose.ui.unit.Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    val cardShape = RoundedCornerShape(21.dp)
    Column(Modifier.fillMaxWidth().pulseIn(440, order.coerceAtMost(6) * 38)
        .clip(cardShape).pulseGlassPaint(cardShape).padding(horizontal = horizontalPadding), content = content)
}

@Composable internal fun Hint(label: Int, error: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Text(stringResource(label), color = if (error) c.error else c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable internal fun Field(label: Int, value: String, secret: Boolean = false, number: Boolean = false,
                              max: Int = 127, change: (String) -> Unit) =
    Field(stringResource(label), value, secret, number, max, change)

@Composable internal fun Field(label: String, value: String, secret: Boolean = false, number: Boolean = false,
                              max: Int = 127, change: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= max) change(it) },
        Modifier.fillMaxWidth().bringFocusedInputIntoView(), singleLine = true,
        label = { Text(label) }, shape = RoundedCornerShape(13.dp),
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.ContentOrLtr),
        keyboardOptions = KeyboardOptions(autoCorrect = false, keyboardType = when {
            secret -> KeyboardType.Password; number -> KeyboardType.Number; else -> KeyboardType.Text
        }), visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
}

@Composable internal fun Toggle(label: Int, value: Boolean, change: (Boolean) -> Unit) = Toggle(stringResource(label), value, change)

@Composable internal fun Toggle(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value,
        interactionSource = remember { MutableInteractionSource() }, indication = PulsePressIndication,
        role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = value, onCheckedChange = null)
    }
}

@Composable internal fun Choice(label: Int, values: List<String>, selected: Int, change: (Int) -> Unit) =
    Choice(stringResource(label), values, selected, change)

@Composable internal fun Choice(label: String, values: List<String>, selected: Int, change: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    Box {
        OutlinedButton(onClick = { expanded = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(13.dp)) {
            Text(values.getOrNull(selected) ?: "—", Modifier.weight(1f))
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = label)
        }
        PulseDropdownPopup(expanded, onDismissRequest = { expanded = false }) {
            values.forEachIndexed { i, text -> PulsePopupOption(text, selected == i, { expanded = false; if (i != selected) change(i) }) }
        }
    }
}

internal class EditorActions(val before: NetworkSnapshot, val writable: Boolean, val blockable: Boolean, val busy: Boolean,
                             val apply: (NetworkPlan) -> Unit, val block: (Binding, Boolean) -> Unit)

@Composable
internal fun EditorActions.Apply(summary: String, title: Int = R.string.net_apply, invalid: Int = R.string.net_invalid,
                                  build: () -> NetworkPlan) {
    var plan by remember { mutableStateOf<NetworkPlan?>(null) }
    var error by remember(summary, title) { mutableStateOf(false) }
    OutlinedButton(onClick = {
        plan = try { build() } catch (_: IllegalArgumentException) { null }
        error = plan == null
    }, enabled = writable && !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.net_apply)) }
    if (!writable) Hint(R.string.net_locked)
    if (error) Hint(invalid, true)
    plan?.let { command ->
        ReviewDialog(title, summary, if (command.reboot) R.string.net_reboot else R.string.net_warning,
            writable && !busy, { plan = null }) { plan = null; apply(command) }
    }
}

@Composable internal fun ReviewDialog(title: Int, summary: String, warning: Int, enabled: Boolean,
                                      close: () -> Unit, submit: () -> Unit) {
    PulseGlassDialog(onDismissRequest = close, title = { Text(stringResource(R.string.pe_confirm_action, stringResource(title))) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(summary); Hint(warning, true); Hint(R.string.pe_live_warning); if (!enabled) Hint(R.string.net_locked)
        }
    }, confirmButton = { Button(onClick = submit, enabled = enabled) { Text(stringResource(R.string.net_apply)) } },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.net_cancel)) } })
}
