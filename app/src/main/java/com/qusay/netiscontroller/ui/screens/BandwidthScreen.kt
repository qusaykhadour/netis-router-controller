package com.qusay.netiscontroller.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.operations.*
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.router.ArpClient
import com.qusay.netiscontroller.di.QosWrites
import com.qusay.netiscontroller.domain.devices.*
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.ui.components.PulseGlassDialog
import com.qusay.netiscontroller.ui.components.PulsePressIndication
import com.qusay.netiscontroller.ui.components.bringFocusedInputIntoView
import com.qusay.netiscontroller.ui.components.pulseGlassSurface
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class BandwidthViewModel @Inject constructor(
    private val repo: RouterRepository,
    private val executor: OperationExecutor,
    @QosWrites private val gate: RouterWriteGate,
) : ViewModel() {
    var snapshot by mutableStateOf<QosSnapshot?>(null); private set
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<Int?>(null); private set
    val writable get() = gate.enabled

    fun refresh() = run(null)
    fun submit(request: OperationRequest) {
        if (writable && request.qosBaseline == snapshot && repo.state.value.connection == ConnectionStatus.CONNECTED) run(request)
        else message = R.string.pulse_error
    }
    private fun run(request: OperationRequest?) {
        if (busy) return
        busy = true; message = null; snapshot = null
        viewModelScope.launch {
            try {
                val result = request?.let { executor.run(it) }
                snapshot = repo.qosSnapshot()
                message = when {
                    snapshot == null || result is OperationResult.Failure -> R.string.pulse_error
                    result is OperationResult.Success -> R.string.pulse_done
                    else -> null
                }
            } finally { busy = false }
        }
    }
}

@Composable internal fun BandwidthScreen(perDevice: Boolean, devices: List<KnownDeviceView>, open: (String)->Unit,
    vm: BandwidthViewModel = hiltViewModel()) {
    LaunchedEffect(vm) { vm.refresh() }
    val c=MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().pulseBackground().imePadding().pulseVerticalScroll()
        .padding(start = 21.dp, end = 21.dp, top = 22.dp, bottom = PulseScrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(if(perDevice) R.string.pulse_per_device else R.string.pulse_global),Modifier.weight(1f),color=c.onBackground,fontWeight=FontWeight.Bold,fontSize=22.sp)
            TextButton(onClick=vm::refresh,enabled=!vm.busy) { Text(stringResource(R.string.dashboard_refresh)) }
        }
        if(vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        vm.message?.let { Text(stringResource(it),color=if(it==R.string.pulse_error) c.error else c.primary) }
        val snapshot=vm.snapshot ?: return@Column
        if(!perDevice) {
            BandwidthEditor(snapshot,null,vm.writable,vm::submit)
            PulseLine(Mark.Clients,stringResource(R.string.pulse_per_device)) { open(PulseRoutes.CLIENTS) }
        } else {
            if(snapshot.qos.enabled==null) {
                Text(stringResource(R.string.pulse_readonly),color=c.error)
            } else if(snapshot.qos.enabled==false) {
                Text(stringResource(R.string.pulse_disabled),color=c.onSurfaceVariant)
                PulseLine(Mark.Speed,stringResource(R.string.pulse_global)) { open(PulseRoutes.QOS) }
            }
            val known=devices.filter { it.status==DeviceStatus.ONLINE }.associateBy { DeviceMerger.normalizeMac(it.mac) }
            val rows=snapshot.clients.mapNotNull { row ->
                val mac=DeviceMerger.normalizeMac(row.mac) ?: return@mapNotNull null
                known[mac]?.let { row to it }
            }
            if(rows.isEmpty()) Text(stringResource(R.string.pulse_empty),color=c.onSurfaceVariant)
            var expanded by remember(snapshot) { mutableStateOf<String?>(null) }
            for ((row,device) in rows) key(row.mac) {
                Column(Modifier.fillMaxWidth().pulseGlassSurface(21.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min=59.dp).clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = PulsePressIndication,
                        role = Role.Button) { expanded=if(expanded==row.mac) null else row.mac }
                        .padding(horizontal = 14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Glyph(Mark.Clients)
                        Column(Modifier.weight(1f)) {
                            Text(device.displayName ?: device.routerHostname ?: row.ip,color=c.onSurface,fontWeight=FontWeight.SemiBold)
                            Text(row.mac,fontSize=12.sp,color=c.onSurfaceVariant)
                        }
                        if((row.qosUpLimit ?: 0)>0 || (row.qosDownLimit ?: 0)>0) Glyph(Mark.Speed,18)
                        Glyph(Mark.Down,16)
                    }
                    if(expanded==row.mac) Column(Modifier.padding(horizontal = 14.dp)) { BandwidthEditor(snapshot,row,vm.writable,vm::submit) }
                }
            }
        }
    }
}

@Composable private fun BandwidthEditor(base: QosSnapshot, client: ArpClient?, writable: Boolean, submit: (OperationRequest)->Unit) {
    val q=base.qos
    val c=MaterialTheme.colorScheme
    val unit=stringResource(if(client==null) R.string.unit_megabits_per_second else R.string.unit_kilobytes_per_second)
    val maximum=if(client==null) base.maximum else 65535
    val rule=client?.let { row -> q.rules.singleOrNull { it.macAddr?.let(DeviceMerger::normalizeMac)==DeviceMerger.normalizeMac(row.mac) } }
    val initialUp=if(client==null) q.speedUp else client.qosUpLimit?.toLong() ?: rule?.ceilUp
    val initialDown=if(client==null) q.speedDown else client.qosDownLimit?.toLong() ?: rule?.ceilDown
    var enabled by remember(base) { mutableStateOf(q.enabled==true) }
    var up by remember(base,client) { mutableStateOf(initialUp?.toString().orEmpty()) }
    var down by remember(base,client) { mutableStateOf(initialDown?.toString().orEmpty()) }
    var review by remember(base,client) { mutableStateOf(false) }
    var remove by remember(base,client) { mutableStateOf(false) }
    val disabling=client==null && q.enabled==true && !enabled
    val digits=if(client==null) 4 else 5
    val valid=bandwidth(up,maximum,digits)!=null && bandwidth(down,maximum,digits)!=null
    val canEdit=if(client==null) q.enabled!=null && q.speedUp!=null && q.speedDown!=null && q.ruleCount==q.rules.size else q.enabled==true
    val proposed=if(client==null) base.line(enabled,up,down,confirmed=!disabling) else base.device(client.mac,up,down)
    val removePlan=client?.let { base.device(it.mac,"0","0",remove=true) }
    Column(Modifier.fillMaxWidth().pulseIn(200,easing=cssEase).background(c.surface,RoundedCornerShape(21.dp)).padding(horizontal=if(client==null) 14.dp else 0.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        if(client==null) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.qos_label),fontWeight=FontWeight.SemiBold,color=c.onSurface)
            Switch(checked=enabled,onCheckedChange={enabled=it},enabled=canEdit)
        }
        @Composable fun field(value:String,label:Int,update:(String)->Unit) {
            OutlinedTextField(value=value,onValueChange={raw ->
                if(raw.length<=digits && raw.all { it.isDigit() }) update(raw.map { it.digitToInt() }.joinToString(""))
            },label={Text(stringResource(label,unit))},singleLine=true,enabled=canEdit && enabled,
                isError=bandwidth(value,maximum,digits)==null,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
                 shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth().bringFocusedInputIntoView())
        }
        field(up,R.string.pulse_up) { up=it };field(down,R.string.pulse_down) { down=it }
        Text(if(client==null) stringResource(R.string.pulse_range,maximum) else stringResource(R.string.pulse_unlimited),color=c.onSurfaceVariant,fontSize=14.sp)
        if((client==null && !canEdit) || (canEdit && valid && proposed==null && !disabling)) Text(stringResource(R.string.pulse_readonly),color=c.error)
        Button(onClick={remove=false;review=true},enabled=canEdit && valid && (proposed!=null || disabling),modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp)) { Text(stringResource(R.string.pulse_review)) }
        if(removePlan!=null) TextButton(onClick={remove=true;review=true}) { Text(stringResource(R.string.pulse_remove)) }
    }
    if(review) PulseGlassDialog(onDismissRequest={review=false},
        title={Text(stringResource(if(remove) R.string.pulse_remove else R.string.pulse_review))},
        text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            client?.let { Text(it.mac) }
            if(disabling) Text(stringResource(R.string.pulse_warn),color=c.error,fontWeight=FontWeight.Bold)
            if(client==null) Text(stringResource(R.string.label_status_summary, stringResource(R.string.qos_label),
                stringResource(if(enabled) R.string.value_enabled else R.string.value_disabled)))
            Text(stringResource(R.string.wifi_change_summary, stringResource(R.string.pulse_up,unit), initialUp?.toString() ?: "—", if(remove) "0" else up))
            Text(stringResource(R.string.wifi_change_summary, stringResource(R.string.pulse_down,unit), initialDown?.toString() ?: "—", if(remove) "0" else down))
            if(!writable) Text(stringResource(R.string.pulse_gate))
        }},confirmButton={TextButton(enabled=writable,onClick={
            val request=when { remove->removePlan; disabling->base.line(false,up,down,confirmed=true); else->proposed }
            review=false;request?.let(submit)
        }) { Text(stringResource(R.string.dialog_confirm)) }},
        dismissButton={TextButton(onClick={review=false}) { Text(stringResource(R.string.cancel)) }})
}
