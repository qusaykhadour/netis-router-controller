package com.qusay.netiscontroller.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.*
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.theme.*
import java.util.Locale
import kotlin.math.max

internal object PulseRoutes {
    const val HOME = "home"
    const val NETWORK = "network"
    const val APPS = "applications"
    const val QOS = "applications/qos"
    const val CLIENTS = "devices/limits"
    const val BLOCKED = "devices/blocked"
    const val GUEST = "network/guest"
    const val LAN = "home/lan"
    const val WAN = "home/wan"
}

private val tabTitles = listOf(R.string.pulse_home,R.string.pulse_network,R.string.pulse_apps,R.string.pulse_system)
private val tabRoutes = listOf(PulseRoutes.HOME,PulseRoutes.NETWORK,PulseRoutes.APPS,AppRoutes.SETTINGS)
private val late = CubicBezierEasing(.17f,.68f,.23f,1.04f)

@Composable internal fun PulseTabs(route: String, open: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val dark = c.background == NightBackground
    val active = when(route) {
        PulseRoutes.NETWORK, PulseRoutes.GUEST, AppRoutes.NETWORK -> 1
        PulseRoutes.APPS, PulseRoutes.QOS, AppRoutes.USAGE -> 2
        AppRoutes.SETTINGS, AppRoutes.ROUTER_INFO, AppRoutes.ROUTER_TOOLS -> 3
        else -> 0
    }
    Row(Modifier.fillMaxWidth().background(if(dark) Color(0xe80c1726) else c.surface).navigationBarsPadding()
        .drawBehind { drawLine(c.outlineVariant, Offset.Zero,Offset(size.width,0f),1.dp.toPx()) }.padding(horizontal=14.dp)) {
        tabRoutes.forEachIndexed { i, dest ->
            val selected = active == i
            val color = if(selected) c.primary else c.onSurfaceVariant
            Column(Modifier.weight(1f).selectable(selected,role=Role.Tab,onClick={if(route!=dest) open(dest)})
                .heightIn(min=72.dp).drawBehind {
                    if(selected) drawLine(color,Offset(center.x-19.5.dp.toPx(),0f),Offset(center.x+19.5.dp.toPx(),0f),2.dp.toPx())
                }, horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp,Alignment.CenterVertically)) {
                Box(Modifier.size(56.dp,33.dp).background(if(!selected) Color.Transparent else if(dark) PulseTint else c.primaryContainer,RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
                    Glyph(listOf(Mark.Home,Mark.Network,Mark.Apps,Mark.System)[i],23,color)
                }
                Text(stringResource(tabTitles[i]),fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=color,lineHeight=19.sp)
            }
        }
    }
}

@Composable private fun SpeedGraph(stamp: Long?, bytes: Long?, dark: Boolean) {
    // Keep only samples from the current view and the most recent minute. Never fill missing data with zeros.
    var samples by remember { mutableStateOf(emptyList<Pair<Long, Long>>()) }
    val shift = remember { Animatable(1f) }
    val draw = remember { Animatable(0f) }
    LaunchedEffect(stamp,bytes) {
        if(stamp==null || bytes==null || bytes<0) { samples=emptyList(); draw.snapTo(0f); return@LaunchedEffect }
        val prev = samples.filter { stamp-it.first in 1L..60_000L }
        samples = (prev + (stamp to bytes)).takeLast(61)
        if(prev.size==1) draw.animateTo(1f,tween(900,easing=cssOut))
        else if(prev.size>1) { shift.snapTo(0f); shift.animateTo(1f,tween(800,easing=CubicBezierEasing(.22f,.7f,.2f,1f))) }
    }
    val c=MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(98.dp)) {
        scale(size.width/330f,size.height/98f,Offset.Zero) {
            val grid=if(dark) Color(0x33a0dbff) else c.outlineVariant
            val dash=PathEffect.dashPathEffect(floatArrayOf(2f,4f))
            repeat(4) { val y=10f+26*it; drawLine(grid,Offset(1f,y),Offset(329f,y),.8f,pathEffect=dash) }
            repeat(7) { val x=3f+54*it; drawLine(grid,Offset(x,10f),Offset(x,88f),.8f,pathEffect=dash) }
            val series=samples
            if(series.isNotEmpty()) {
                val peak=max(6_291_456L,series.maxOf { it.second }).toFloat()
                val newest=series.last().first
                val path=Path(); var x=0f; var y=0f; var start=0f
                series.forEachIndexed { i, point ->
                    val nx=327f-(newest-point.first)*324f/60_000f
                    val previous=series.getOrNull(i-1)?.second ?: point.second
                    val value=previous+(point.second-previous)*shift.value
                    val ny=88f-78f*value/peak
                    if(i==0) { start=nx;path.moveTo(nx,ny) } else {
                        val dx=nx-x; path.cubicTo(nx-dx*6/10.8f,y,nx-dx*5/10.8f,ny,nx,ny)
                    }
                    x=nx; y=ny
                }
                val area=Path().apply { addPath(path);lineTo(x,89f);lineTo(start,89f);close() }
                val stroke=if(dark) Brush.horizontalGradient(0f to Color(0xff4790ff),.6f to Color(0xff45cfff),1f to Color(0xff7bf6ff),endX=330f)
                    else Brush.horizontalGradient(listOf(c.primary,c.secondary),endX=330f)
                drawPath(area,Brush.verticalGradient(listOf(if(dark) Color(0x6e39bbff) else c.primaryContainer,Color(0x04158fff)),startY=10f,endY=89f))
                drawPath(path,stroke,style=Stroke(2.6f,cap=StrokeCap.Round,pathEffect=PathEffect.dashPathEffect(floatArrayOf(650f,650f),650f*(1f-draw.value))))
                drawLine(c.primary.copy(alpha=.5f),Offset(x,y),Offset(x,89f),1f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(3f,3f)))
                drawCircle(if(dark) Color(0x3359eaff) else c.primary.copy(alpha=.2f),10f,Offset(x,y))
                drawCircle(if(dark) Color(0xffcbffff) else c.surface,4f,Offset(x,y))
                drawCircle(if(dark) Color(0xff3adfff) else c.primary,4f,Offset(x,y),style=Stroke(2f))
            }
        }
    }
}

@Composable private fun PulseSpeed(state: RouterRepositoryState) {
    val c=MaterialTheme.colorScheme; val dark=c.background==NightBackground
    val shape=RoundedCornerShape(21.dp)
    val online=state.connection==ConnectionStatus.CONNECTED
    val bytes=state.dashboard?.connSpeedBytesPerSec?.takeIf { online && it>=0 }
    val connected=if(online) state.dashboard?.connected else false
    val status=if(connected==true) successAccent else c.onSurfaceVariant
    val breath by rememberInfiniteTransition(label="Status").animateFloat(1f,.43f,infiniteRepeatable(tween(1100,easing=cssEase),RepeatMode.Reverse),label="Live")
    Column(Modifier.fillMaxWidth().heightIn(min=265.dp).pulseIn().clip(shape).drawWithCache {
        val fill=angled(155f,size.width,size.height,0f to Color(0xb8193550),.67f to Color(0xa3102338),1f to Color(0xbd112238))
        onDrawBehind { if(dark) drawRect(fill) else drawRect(c.surface) }
    }.border(1.dp,if(dark) Color(0x399ad6ff) else c.outlineVariant,shape).padding(horizontal=18.dp,vertical=17.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            Text(stringResource(R.string.pulse_speed),Modifier.weight(1f),fontSize=16.sp,fontWeight=FontWeight.SemiBold,color=if(dark) Color(0xffcae1f6) else c.onSurface)
            Row(Modifier.background(status.copy(alpha=.08f),RoundedCornerShape(40.dp)).padding(horizontal=13.dp,vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).graphicsLayer { alpha=if(connected==true) breath else 1f }.background(status,RoundedCornerShape(50)))
                Text(when(connected){true->stringResource(R.string.connected);false->stringResource(R.string.offline);null->"—"},color=status,fontSize=15.sp,lineHeight=21.sp)
            }
        }
        val rise=remember { Animatable(1f) }
        LaunchedEffect(bytes) { rise.snapTo(0f);rise.animateTo(1f,tween(340,easing=cssOut)) }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=4.dp),horizontalArrangement=Arrangement.spacedBy(9.dp,Alignment.End)) {
                Text(bytes?.let { String.format(Locale.US,"%.2f",it/1048576.0) } ?: "—",Modifier.alignByBaseline().graphicsLayer { alpha=.55f+.45f*rise.value;translationY=4.dp.toPx()*(1-rise.value) },color=c.onSurface,fontSize=49.sp,lineHeight=49.sp,letterSpacing=(-2).sp,fontWeight=FontWeight.Medium)
                Text("MB/s",Modifier.alignByBaseline(),color=c.primary,fontSize=17.sp,fontWeight=FontWeight.Medium)
            }
        }
        Text(stringResource(R.string.pulse_estimate),color=c.onSurfaceVariant,fontSize=14.5.sp,lineHeight=21.sp)
        SpeedGraph(state.dashboardUpdatedAt,bytes,dark)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                for(id in listOf(R.string.pulse_minute,R.string.pulse_half,R.string.pulse_now)) Text(stringResource(id),fontSize=12.sp,lineHeight=17.sp,color=c.onSurfaceVariant)
            }
        }
    }
}

@Composable internal fun PulseLine(mark: Mark,label: String,value: String="",click: ()->Unit) {
    val c=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min=59.dp).clickable(onClick=click),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
        Box(Modifier.size(37.dp).background(if(c.background==NightBackground) PulseTint else c.primaryContainer,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) { Glyph(mark) }
        Text(label,Modifier.weight(1f),color=c.onSurface,fontWeight=FontWeight.SemiBold,fontSize=17.sp)
        if(value.isNotEmpty()) Text(value,color=c.onSurfaceVariant,fontSize=14.sp)
        Glyph(if(LocalLayoutDirection.current==LayoutDirection.Rtl) Mark.Left else Mark.Right,16,c.onSurfaceVariant)
    }
}

@Composable internal fun HomeScreen(state: RouterRepositoryState,devices: List<KnownDeviceView>,open: (String)->Unit) {
    val c=MaterialTheme.colorScheme; val dark=c.background==NightBackground
    val d=state.dashboard; val count=devices.count { it.status==DeviceStatus.ONLINE }
    val settings=stringResource(R.string.settings)
    val shape=RoundedCornerShape(21.dp)
    Column(Modifier.fillMaxSize().pulseBackground().verticalScroll(rememberScrollState()).padding(horizontal=21.dp,vertical=10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min=81.dp).pulseIn(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            Box(Modifier.size(49.dp).background(if(dark) PulseTint else c.primaryContainer,RoundedCornerShape(16.dp)).border(1.dp,c.primary.copy(alpha=.15f),RoundedCornerShape(16.dp)),contentAlignment=Alignment.Center) { Glyph(Mark.Router) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.pulse_title),fontSize=28.sp,lineHeight=35.sp,color=c.onBackground,fontWeight=FontWeight.Bold)
                Text("Netis ${d?.model.orEmpty()}",Modifier.padding(top=3.dp),fontSize=14.sp,color=c.onSurfaceVariant)
            }
            IconButton(onClick={open(AppRoutes.SETTINGS)},modifier=Modifier.semantics { contentDescription=settings }.background(c.surface,RoundedCornerShape(50)).border(1.dp,c.outlineVariant,RoundedCornerShape(50))) { Glyph(Mark.Gear,23,c.onSurface) }
        }
        Spacer(Modifier.height(8.dp));PulseSpeed(state)
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Glyph(Mark.Clock,18,c.onSurfaceVariant);Text(stringResource(R.string.pulse_uptime),Modifier.weight(1f),color=c.onSurfaceVariant,fontSize=15.sp)
            Text(d?.uptimeSeconds?.let { String.format(Locale.US,"%02dd : %02dh : %02dm",it/86400,it/3600%24,it/60%60) } ?: "—",color=c.onSurface,fontSize=14.sp)
        }
        Column(Modifier.fillMaxWidth().pulseIn(460,130,late).clip(shape).drawWithCache {
            val fill=angled(130f,size.width,size.height,0f to Color(0xe0152538),1f to Color(0xd6111e2f))
            onDrawBehind { if(dark) drawRect(fill) else drawRect(c.surface) }
        }.border(1.dp,c.outlineVariant,shape).padding(horizontal=14.dp,vertical=1.dp)) {
            PulseLine(Mark.Clients,stringResource(R.string.pulse_clients),if(state.dashboardUpdatedAt==null) "—" else stringResource(R.string.pulse_count,count)){open(AppRoutes.DEVICES)}
            HorizontalDivider(Modifier.padding(start=51.dp))
            PulseLine(Mark.Wifi,stringResource(R.string.pulse_wifi),"2.4 GHz"){open(AppRoutes.WIFI)}
            HorizontalDivider(Modifier.padding(start=51.dp))
            PulseLine(Mark.Lan,stringResource(R.string.pulse_lan),state.wanLan?.lanIpAddr ?: d?.lanIp ?: "—"){open(PulseRoutes.LAN)}
            HorizontalDivider(Modifier.padding(start=51.dp))
            PulseLine(Mark.Globe,stringResource(R.string.pulse_wan),state.wanLan?.connectionType ?: "—"){open(PulseRoutes.WAN)}
        }
        Row(Modifier.fillMaxWidth().heightIn(min=45.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            Text(stringResource(R.string.pulse_quick),fontSize=19.sp,fontWeight=FontWeight.Bold,color=c.onBackground)
            Row(Modifier.heightIn(min=44.dp).clickable { open(AppRoutes.ROUTER_TOOLS) },horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
                Glyph(Mark.Restart,18,c.onSurfaceVariant);Text(stringResource(R.string.pulse_restart),fontSize=15.sp,color=c.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().pulseIn(460,130,late),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            val items=listOf(Triple(Mark.Guest,R.string.pulse_guest,PulseRoutes.GUEST),Triple(Mark.Speed,R.string.pulse_limits,PulseRoutes.QOS),Triple(Mark.Ban,R.string.pulse_block,PulseRoutes.BLOCKED))
            items.forEach { (icon,id,route) ->
                val corner=RoundedCornerShape(15.dp)
                Row(Modifier.weight(if(icon==Mark.Speed) 1.35f else 1f).heightIn(min=50.dp).clip(corner).background(if(dark) Color(0xff122239) else c.surface).border(1.dp,if(dark) Color(0x2390bbec) else c.outlineVariant,corner).clickable { open(route) },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally)) {
                    Glyph(icon,19);Text(stringResource(id),fontWeight=FontWeight.SemiBold,fontSize=15.sp,lineHeight=20.sp,color=c.onSurface)
                }
            }
        }
    }
}

@Composable internal fun PulseSection(route: String,state: RouterRepositoryState,open: (String)->Unit) {
    val c=MaterialTheme.colorScheme
    val title=when(route) {
        PulseRoutes.NETWORK->R.string.pulse_network; PulseRoutes.APPS->R.string.pulse_apps
        PulseRoutes.GUEST->R.string.wifi_guest_networks; PulseRoutes.BLOCKED->R.string.pulse_blacklist
        PulseRoutes.LAN->R.string.pulse_lan;else->R.string.pulse_wan
    }
    Column(Modifier.fillMaxSize().pulseBackground().verticalScroll(rememberScrollState()).padding(21.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Text(stringResource(title),fontSize=28.sp,fontWeight=FontWeight.Bold,color=c.onBackground,modifier=Modifier.padding(vertical=12.dp))
        @Composable fun item(mark: Mark,id: Int,target: String,value: String="") {
            Box(Modifier.fillMaxWidth().background(c.surface,RoundedCornerShape(21.dp)).padding(horizontal=15.dp)) {
                PulseLine(mark,stringResource(id),value) { open(target) }
            }
        }
        when(route) {
            PulseRoutes.NETWORK -> {
                item(Mark.Guest,R.string.wifi_guest_networks,PulseRoutes.GUEST)
                item(Mark.Wifi,R.string.pulse_wifi,AppRoutes.WIFI)
                item(Mark.Lan,R.string.pulse_lan,PulseRoutes.LAN)
                item(Mark.Globe,R.string.pulse_wan,PulseRoutes.WAN)
            }
            PulseRoutes.APPS -> {
                item(Mark.Speed,R.string.pulse_limits,PulseRoutes.QOS)
                item(Mark.Ban,R.string.pulse_blacklist,PulseRoutes.BLOCKED)
                item(Mark.Clock,R.string.usage,AppRoutes.USAGE)
            }
            PulseRoutes.GUEST -> {
                val guest=state.wlan?.let { data -> data.wl2gIdx?.let { idx -> data.slots.find { it.index==idx+2 } } }
                item(Mark.Wifi,R.string.pulse_wifi,AppRoutes.WIFI,guest?.ssid ?: "—")
                Text(stringResource(R.string.wifi_guest_read_only),color=c.onSurfaceVariant)
            }
            PulseRoutes.BLOCKED -> {
                val denied=state.filter?.list?.filter { it.rule==0 }
                item(Mark.Clients,R.string.pulse_clients,AppRoutes.DEVICES,denied?.size?.toString() ?: "—")
                denied?.forEach { Text(it.mac,color=c.onSurface,modifier=Modifier.padding(14.dp)) }
            }
            PulseRoutes.LAN -> item(Mark.Lan,R.string.dashboard_lan,AppRoutes.NETWORK,state.wanLan?.lanIpAddr ?: state.dashboard?.lanIp ?: "—")
            PulseRoutes.WAN -> item(Mark.Globe,R.string.dashboard_wan,AppRoutes.NETWORK,state.wanLan?.wanIp ?: state.dashboard?.wanIp ?: "—")
        }
    }
}
