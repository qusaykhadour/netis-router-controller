package com.qusay.netiscontroller.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.qusay.netiscontroller.R
import com.qusay.netiscontroller.data.router.WanConnectionType
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.model.*
import com.qusay.netiscontroller.ui.components.PulseHeroCard
import com.qusay.netiscontroller.ui.components.PulseHeroGutter
import com.qusay.netiscontroller.ui.components.PulsePressIndication
import com.qusay.netiscontroller.ui.components.uptimeLabel
import com.qusay.netiscontroller.ui.navigation.AppRoutes
import com.qusay.netiscontroller.ui.screens.settings.ApplicationCards
import com.qusay.netiscontroller.ui.screens.settings.Glass
import com.qusay.netiscontroller.ui.screens.settings.WirelessCards
import com.qusay.netiscontroller.ui.theme.*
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
        PulseRoutes.NETWORK, PulseRoutes.GUEST, AppRoutes.NETWORK, AppRoutes.WIFI, PulseRoutes.WAN, PulseRoutes.LAN -> 1
        PulseRoutes.APPS, PulseRoutes.QOS, AppRoutes.USAGE -> 2
        AppRoutes.SETTINGS, AppRoutes.ROUTER_INFO, AppRoutes.ROUTER_TOOLS -> 3
        else -> 0
    }
    val shape = RoundedCornerShape(25.dp)
    val glass = if (dark) listOf(Color(0xe80c1726), c.surface.copy(alpha = .88f))
        else listOf(c.surface.copy(alpha = .96f), c.surfaceContainer.copy(alpha = .9f))
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 7.dp)
        .height(IntrinsicSize.Min).pulseOutline(shape, c.outlineVariant)
        .background(Brush.verticalGradient(glass), shape).selectableGroup()) {
        tabRoutes.forEachIndexed { i, dest ->
            val selected = active == i
            val color = if(selected) c.primary else c.onSurfaceVariant
            // The equal-width cells share the bar's outer clip; Row mirrors their placement in RTL.
            Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 72.dp)
                .selectable(selected, interactionSource = remember { MutableInteractionSource() },
                    indication = PulsePressIndication, role = Role.Tab, onClick = { if (route != dest) open(dest) })
                .drawBehind {
                    if(selected) drawLine(color,Offset(center.x-14.dp.toPx(),5.dp.toPx()),Offset(center.x+14.dp.toPx(),5.dp.toPx()),2.dp.toPx(), cap = StrokeCap.Round)
                }, horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp,Alignment.CenterVertically)) {
                Box(Modifier.size(56.dp,33.dp).background(if(!selected) Color.Transparent else if(dark) PulseTint else c.primaryContainer,RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
                    Glyph(listOf(Mark.Home,Mark.Network,Mark.Apps,Mark.System)[i],23,color)
                }
                Text(stringResource(tabTitles[i]),fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=color,lineHeight=19.sp,textAlign=TextAlign.Center)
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
                drawPath(path,stroke,style=Stroke(if(dark) 2.6f else 3.4f,cap=StrokeCap.Round,pathEffect=PathEffect.dashPathEffect(floatArrayOf(650f,650f),650f*(1f-draw.value))))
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
    val online=state.connection==ConnectionStatus.CONNECTED
    val bytes=state.dashboard?.connSpeedBytesPerSec?.takeIf { online && it>=0 }
    val connected=if(online) state.dashboard?.connected else false
    val status=if(connected==true) successAccent else c.onSurfaceVariant
    val breath by rememberInfiniteTransition(label="Status").animateFloat(1f,.43f,infiniteRepeatable(tween(1100,easing=cssEase),RepeatMode.Reverse),label="Live")
    PulseHeroCard {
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
                Text(bytes?.let { stringResource(R.string.value_decimal_2, it / 1048576.0) } ?: "—",Modifier.alignByBaseline().graphicsLayer { alpha=.55f+.45f*rise.value;translationY=4.dp.toPx()*(1-rise.value) },color=c.onSurface,fontSize=49.sp,lineHeight=49.sp,letterSpacing=(-2).sp,fontWeight=FontWeight.Medium)
                Text(stringResource(R.string.unit_megabytes_per_second),Modifier.alignByBaseline(),color=c.primary,fontSize=17.sp,fontWeight=FontWeight.Medium)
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
    Row(Modifier.fillMaxWidth().heightIn(min=59.dp).clickable(
        interactionSource = remember { MutableInteractionSource() }, indication = PulsePressIndication,
        role = Role.Button, onClick = click).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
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
    Column(Modifier.fillMaxSize().pulseBackground().pulseVerticalScroll()
        .padding(start = PulseHeroGutter, end = PulseHeroGutter, top = 22.dp, bottom = PulseScrollBottomPadding)) {
        Row(Modifier.fillMaxWidth().heightIn(min=81.dp).pulseIn(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            Box(Modifier.size(49.dp).background(if(dark) PulseTint else c.primaryContainer,RoundedCornerShape(16.dp)).border(1.dp,c.primary.copy(alpha=.15f),RoundedCornerShape(16.dp)),contentAlignment=Alignment.Center) { Glyph(Mark.Router) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.pulse_title),fontSize=28.sp,lineHeight=35.sp,color=c.onBackground,fontWeight=FontWeight.Bold)
                Text(d?.model?.let { stringResource(R.string.router_brand_model, it) } ?: stringResource(R.string.router_brand),Modifier.padding(top=3.dp),fontSize=14.sp,color=c.onSurfaceVariant)
            }
            IconButton(onClick={open(AppRoutes.SETTINGS)},modifier=Modifier.semantics { contentDescription=settings }.background(c.surface,RoundedCornerShape(50)).border(1.dp,c.outlineVariant,RoundedCornerShape(50))) { Glyph(Mark.Gear,23,c.onSurface) }
        }
        Spacer(Modifier.height(8.dp));PulseSpeed(state)
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Glyph(Mark.Clock,18,c.onSurfaceVariant);Text(stringResource(R.string.pulse_uptime),Modifier.weight(1f),color=c.onSurfaceVariant,fontSize=15.sp)
            Text(uptimeLabel(d?.uptimeSeconds, compact = true) ?: "—",color=c.onSurface,fontSize=14.sp)
        }
        Column(Modifier.fillMaxWidth().pulseIn(460,130,late).clip(shape).drawWithCache {
            val fill=angled(130f,size.width,size.height,0f to Color(0xe0152538),1f to Color(0xd6111e2f))
            onDrawBehind { if(dark) drawRect(fill) else drawRect(c.surface) }
        }.border(1.dp,c.outlineVariant,shape).padding(vertical=1.dp)) {
            PulseLine(Mark.Clients,stringResource(R.string.pulse_clients),if(state.dashboardUpdatedAt==null) "—" else pluralStringResource(R.plurals.connected_device_count,count,count)){open(AppRoutes.DEVICES)}
            HorizontalDivider(Modifier.padding(start=65.dp,end=14.dp))
            PulseLine(Mark.Wifi,stringResource(R.string.pulse_wifi),stringResource(R.string.wifi_band_24)){open(AppRoutes.WIFI)}
            HorizontalDivider(Modifier.padding(start=65.dp,end=14.dp))
            PulseLine(Mark.Lan,stringResource(R.string.pulse_lan),state.wanLan?.lanIpAddr ?: d?.lanIp ?: "—"){open(PulseRoutes.LAN)}
            HorizontalDivider(Modifier.padding(start=65.dp,end=14.dp))
            val wanTypeLabel = when (state.wanLan?.connectionType) {
                WanConnectionType.DHCP -> R.string.label_dhcp
                WanConnectionType.STATIC -> R.string.net_static_ip
                WanConnectionType.PPPOE -> R.string.tech_pppoe
                WanConnectionType.DUAL_PPPOE -> R.string.wan_dual_pppoe
                WanConnectionType.L2TP -> R.string.tech_l2tp
                WanConnectionType.PPTP -> R.string.tech_pptp
                null -> null
            }
            PulseLine(Mark.Globe,stringResource(R.string.pulse_wan),wanTypeLabel?.let { stringResource(it) } ?: "—"){open(PulseRoutes.WAN)}
        }
        Row(Modifier.fillMaxWidth().heightIn(min=45.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.pulse_quick),fontSize=19.sp,fontWeight=FontWeight.Bold,color=c.onBackground)
        }
        val quick = listOf(Triple(Mark.Guest,R.string.pulse_guest,PulseRoutes.GUEST),
            Triple(Mark.Speed,R.string.pulse_limits,PulseRoutes.QOS), Triple(Mark.Ban,R.string.pulse_block,PulseRoutes.BLOCKED),
            Triple(Mark.Restart,R.string.pulse_restart,AppRoutes.ROUTER_TOOLS))
        Column(Modifier.fillMaxWidth().pulseIn(460,130,late), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (icon, id, route) ->
                        val corner = RoundedCornerShape(15.dp)
                        Row(Modifier.weight(1f).fillMaxHeight().heightIn(min = 54.dp)
                            .pulseOutline(corner, c.outlineVariant).background(if(dark) c.surfaceVariant else c.surface, corner)
                            .clickable(interactionSource = remember { MutableInteractionSource() },
                                indication = PulsePressIndication, role = Role.Button) { open(route) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                            Glyph(icon, 18)
                            Text(stringResource(id), fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                                lineHeight = 20.sp, color = c.onSurface, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun PulseSection(route: String,state: RouterRepositoryState,open: (String)->Unit) {
    val c=MaterialTheme.colorScheme
    val title=when(route) {
        PulseRoutes.APPS->R.string.pulse_apps
        PulseRoutes.GUEST->R.string.wifi_guest_networks
        else->R.string.pulse_blacklist
    }
    Column(Modifier.fillMaxSize().pulseBackground().imePadding().pulseVerticalScroll()
        .padding(start = 17.dp, end = 17.dp, top = 22.dp, bottom = PulseScrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(stringResource(title),fontSize=26.sp,fontWeight=FontWeight.Bold,color=c.onBackground,modifier=Modifier.pulseIn().padding(vertical=10.dp))
        @Composable fun item(mark: Mark,id: Int,target: String,value: String="") {
            Glass(1, horizontalPadding = 0.dp) {
                PulseLine(mark,stringResource(id),value) { open(target) }
            }
        }
        when(route) {
            PulseRoutes.APPS -> ApplicationCards(open)
            PulseRoutes.GUEST -> {
                WirelessCards(state.wlan, guestOnly = true)
            }
            PulseRoutes.BLOCKED -> {
                val denied=state.filter?.list?.filter { it.rule==0 }
                item(Mark.Clients,R.string.pulse_clients,AppRoutes.DEVICES,denied?.size?.toString() ?: "—")
                denied?.forEach { Glass(2) { Text(it.mac,color=c.onSurface,modifier=Modifier.padding(vertical=14.dp)) } }
            }
        }
    }
}
