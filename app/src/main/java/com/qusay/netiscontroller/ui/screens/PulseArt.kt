package com.qusay.netiscontroller.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.qusay.netiscontroller.ui.theme.LocalPulseColors
import kotlin.math.*

internal val cssEase = CubicBezierEasing(.25f,.1f,.25f,1f)
internal val cssOut = CubicBezierEasing(0f,0f,.58f,1f)
internal val PulseRouterArtHeight = 275.dp
private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

// Source paths and view boxes from the Pulse SVGs, not Material substitutes.
internal enum class Mark(val d: String) {
    Home("M3 10 12 3 21 10V19Q21 21 19 21H15V14H9V21H5Q3 21 3 19Z"),
    Network("M9 3H15V8H9ZM3 16H9V21H3ZM15 16H21V21H15ZM12 8V12M6 16V12H18V16"),
    Apps("M3 5Q3 3 5 3H8Q10 3 10 5V8Q10 10 8 10H5Q3 10 3 8ZM14 5Q14 3 16 3H19Q21 3 21 5V8Q21 10 19 10H16Q14 10 14 8ZM3 16Q3 14 5 14H8Q10 14 10 16V19Q10 21 8 21H5Q3 21 3 19ZM17.5 14V21M14 17.5H21"),
    System("M4 6H13M17 6H21M4 18H7M11 18H21M4 12H7M11 12H21M13 6a2 2 0 1 0 4 0 2 2 0 0 0-4 0M7 12a2 2 0 1 0 4 0 2 2 0 0 0-4 0M7 18a2 2 0 1 0 4 0 2 2 0 0 0-4 0"),
    Globe("M2.4 12a9.6 9.6 0 1 0 19.2 0 9.6 9.6 0 1 0-19.2 0M2.5 12h19M12 2.4C6.6 7 6.6 17 12 21.6C17.4 17 17.4 7 12 2.4Z"),
    Clients("M10 17H4Q2 17 2 15V6Q2 4 4 4H17Q19 4 19 6V7M6 20H11M8 17v3M14 10H21V21H14ZM17 18.5H18"),
    Wifi("M2 8.4Q12-.5 22 8.4M5.5 12Q12 6 18.5 12M9 15.5Q12 12.7 15 15.5M11.7 19a.3.3 0 1 0 .6 0 .3.3 0 1 0-.6 0"),
    Lock("M5 12Q5 10 7 10H17Q19 10 19 12V19Q19 21 17 21H7Q5 21 5 19ZM8 10V7a4 4 0 0 1 8 0V10M12 14V17"),
    Eye("M1.7 12Q12-3.3 22.3 12 12 27.3 1.7 12ZM9 12a3 3 0 1 0 6 0 3 3 0 1 0-6 0"),
    Gear("M10 2.5H14L14.8 5.2L17 6.5L19.6 5.9L21.7 9.4L19.8 11.3V13L21.6 14.8L19.5 18.3L17 17.6L14.8 19L14 21.5H10L9.2 19L7 17.6L4.5 18.3L2.4 14.8L4.2 13V11L2.4 9.2L4.5 5.7L7 6.5L9.2 5.2ZM8.5 12a3.5 3.5 0 1 0 7 0 3.5 3.5 0 1 0-7 0"),
    Mode("M2.5 12a9.5 9.5 0 1 0 19 0 9.5 9.5 0 1 0-19 0M12 2.5V21.5M15 4V20M18 6V18"),
    Edit("M4 16 16 4Q17.5 2.5 19 4L20 5Q21.5 6.5 20 8L8 20 3 21ZM14 6 18 10"),
    Left("M15 5 8 12 15 19"), Right("M9 5 16 12 9 19"), Down("M5 9 12 16 19 9"),
    ArrowLeft("M21 12H3M11 4 3 12 11 20"), ArrowRight("M3 12H21M13 4 21 12 13 20"),
    Clock("M2.5 12a9.5 9.5 0 1 0 19 0 9.5 9.5 0 1 0-19 0M12 6.5V12L15.5 14"),
    Restart("M20 10a8.4 8.4 0 1 1-2.1-4L20 8M20 3V8H15"),
    Speed("M3.4 17.5a10 10 0 1 1 17.2 0ZM11 14a1 1 0 1 0 2 0 1 1 0 0 0-2 0M13 13 17 8M5.5 12H6.5M8 8 8.6 8.6M12 6V7"),
    Guest("M4 20V18A5 5 0 0 1 9 13H11A5 5 0 0 1 16 18V20M6 7a4 4 0 1 0 8 0 4 4 0 0 0-8 0M17 10H23M20 7V13"),
    Ban("M2.5 12a9.5 9.5 0 1 0 19 0 9.5 9.5 0 1 0-19 0M5.3 5.3 18.7 18.7"),
    Router("M3 13Q3 11 5 11H19Q21 11 21 13V18Q21 20 19 20H5Q3 20 3 18ZM5 11V5M19 11V5M12 11V3M6 15.5H7M10 15.5H11M16 15.5H18"),
    Lan("M3 5H21V17H16V20H8V17H3ZM7 5V10M10.3 5V10M13.7 5V10M17 5V10"),
    Port("M3 5H16V19H3ZM9 12H22M18 8 22 12 18 16"),
    Shield("M12 2 21 6V11Q21 18 12 22 3 18 3 11V6ZM8 12 11 15 16 9"),
    Multicast("M6 4a2 2 0 1 0 0 4 2 2 0 0 0 0-4M16 9h5v5h-5ZM16 17h5v5h-5ZM6 8v11h10M6 12h10"),
    Tv("M3 7H21V20H3ZM8 3l4 4 4-4M8 23h8"),
    Logo("M3 15l6-10M9 21 19 5M19 21 26 10")
}

@Composable internal fun Glyph(mark: Mark, side: Int = 22, color: Color = MaterialTheme.colorScheme.primary) {
    val outline = remember(mark) { path(mark.d) }
    val logo = mark == Mark.Logo
    Canvas(if (logo) Modifier.size(29.dp,26.dp) else Modifier.size(side.dp)) {
        scale(size.width / (if (logo) 29f else 24f), pivot = Offset.Zero) {
            drawPath(outline, color, style = Stroke(if (logo) 3.9f else 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

internal fun angled(degrees: Float, w: Float, h: Float, vararg stops: Pair<Float, Color>): Brush {
    val a = degrees * PI / 180
    val dx = sin(a).toFloat(); val dy = -cos(a).toFloat()
    val half = Offset(w/2,h/2)
    val delta = Offset(dx,dy) * ((w*abs(dx) + h*abs(dy))/2)
    return Brush.linearGradient(*stops, start = half - delta, end = half + delta)
}

internal val LocalPulseCanvas = staticCompositionLocalOf { false }

@Composable internal fun Modifier.pulseBackground(force: Boolean = false): Modifier {
    if (LocalPulseCanvas.current && !force) return this
    val c = MaterialTheme.colorScheme
    val dark = LocalPulseColors.current.isDark
    return graphicsLayer().drawWithCache {
        val w = size.width; val h = size.height
        val base = if (dark) listOf(Color(0xff0b182a),Color(0xff060e19)) else listOf(c.background,c.background)
        val center = Offset(w*.68f,0f)
        val radius = (w*1.05f).coerceAtLeast(1f)
        val glow = Brush.radialGradient(0f to if (dark) Color(0xff142d49) else c.primaryContainer,
            .83f to Color.Transparent, center = center, radius = radius)
        val bg = Brush.verticalGradient(base)
        onDrawBehind {
            drawRect(bg)
            scale(1f, h*.63f/radius, center) {
                drawCircle(glow, radius, center)
            }
        }
    }
}

@Composable internal fun Modifier.pulseIn(ms: Int = 540, delay: Int = 0, easing: Easing = CubicBezierEasing(.16f,.8f,.29f,1f)): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f,tween(ms,delay,easing)) }
    return graphicsLayer {
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = progress.value.coerceIn(0f,1f)
        translationY = 19.dp.toPx()*(1-progress.value)
    }
}

@Composable internal fun RouterArt(autoLogin: Boolean, modifier: Modifier = Modifier) {
    val flash = remember { Animatable(0f) }
    LaunchedEffect(autoLogin) {
        if (autoLogin) flash.animateTo(1f,tween(390,easing=cssEase))
        flash.animateTo(0f,tween(390,easing=cssEase))
    }
    val loop = rememberInfiniteTransition(label="Router")
    val spin by loop.animateFloat(0f,360f,infiniteRepeatable(tween(26000,easing=LinearEasing)),label="Orbit")
    val wave by loop.animateFloat(0f,1f,infiniteRepeatable(tween(2800,easing=LinearEasing)),label="Waves")
    val drift by loop.animateFloat(0f,-5f,infiniteRepeatable(tween(2000,easing=CubicBezierEasing(.42f,0f,.58f,1f)),RepeatMode.Reverse),label="Float")
    val spark by loop.animateFloat(1f,.43f,infiniteRepeatable(tween(850,easing=cssEase),RepeatMode.Reverse),label="LED")
    val face = remember { path("M84 186Q82 182 91 178L127 155Q131 152 139 152H273Q281 152 285 155L321 178Q330 182 328 186L326 205Q325 213 313 214H99Q87 213 86 205Z") }
    val top = remember { path("M85 184Q84 182 91 178L127 155Q131 152 139 152H273Q281 152 285 155L321 178Q330 182 327 185Q325 189 314 189H98Q86 189 85 184Z") }
    val wifi = remember { path("M-12 0Q0 -11 12 0M-7 5Q0 -1 7 5M0 10h.2") }
    Box(modifier.fillMaxWidth().height(PulseRouterArtHeight).graphicsLayer {
        scaleX = 1f + .04f*flash.value; scaleY = scaleX
    }.drawWithCache {
        val pivot = Offset(206f,152f)
        val rod = Brush.horizontalGradient(0f to Color(0xff8edcff),.16f to Color(0xff43617f),.38f to Color(0xff2c465f),.85f to Color(0xff07131f),1f to Color(0xff69c4fc),startX=-5.8f,endX=5.8f)
        val front = Brush.verticalGradient(0f to Color(0xff284360),.25f to Color(0xff182b40),.9f to Color(0xff061322),1f to Color(0xff4795c6),startY=152f,endY=214f)
        val lid = Brush.linearGradient(0f to Color(0xff6188a8),.5f to Color(0xff344e6d),1f to Color(0xff1e344e),start=Offset(85f,152f),end=Offset(86.5f,191.3f))
        val ray = Brush.horizontalGradient(0f to Color.Transparent,.54f to Color(0xff75efff),1f to Color.Transparent,startX=94f,endX=318f)
        val dots = Stroke(2f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(1f,10f)))
        val unit = min(size.width/412f, size.height/275f)
        onDrawBehind {
            translate(center.x-206*unit,center.y-152*unit) { scale(unit,pivot=Offset.Zero) {
                repeat(5) { drawCircle(Color(0xff5bb8ef),53f+26*it,pivot,.26f-.05f*it,Stroke(.8f)) }
                rotate(spin,pivot) {
                    drawCircle(Color(0xff5bb8ef),125f,pivot,.48f,dots)
                    drawCircle(Color(0xff8be9ff),2.5f,Offset(79f,158f)); drawCircle(Color(0xff8be9ff),2f,Offset(288f,61f))
                    drawCircle(Color(0xff8be9ff),2f,Offset(337f,184f)); drawCircle(Color(0xff8be9ff),1.7f,Offset(91f,79f))
                }
                repeat(2) {
                    val p = (wave+it*.5f)%1f
                    val b = if(p<.23f) cssOut.transform(p/.23f) else 1-cssOut.transform((p-.23f)/.77f)
                    drawCircle(Color(0xff74dbff),112f*(.62f+.68f*cssOut.transform(p)),pivot,.6f*b,Stroke(1f))
                }
                fun aura(y: Float, xRadius: Float, yRadius: Float) {
                    val at = Offset(206f,y)
                    scale(1f,yRadius/xRadius,at) { drawCircle(Brush.radialGradient(listOf(Color(0x9942c9ff),Color(0x000485fa)),at,xRadius),xRadius,at) }
                }
                aura(201f,203f,89f); aura(228f,137f,15f)
                drawOval(Color(0x4270dcff),Offset(40f,205f),Size(332f,46f),style=Stroke(.9f))
                drawOval(Color(0x7570dcff),Offset(81f,212f),Size(250f,32f),style=Stroke(.9f))
                translate(top=drift) {
                    fun antenna(x: Float,y: Float,angle: Float) = translate(x,y) {
                        rotate(angle,Offset.Zero) {
                            drawRoundRect(rod,Offset(-5.8f,-111f),Size(11.6f,114f),CornerRadius(5.8f))
                            drawRoundRect(Color(0xa69addff),Offset(-5.8f,-111f),Size(11.6f,114f),CornerRadius(5.8f),style=Stroke(.65f))
                            drawRoundRect(rod,Offset(-6.5f,-20f),Size(13f,26f),CornerRadius(3f))
                            repeat(2) { val v=-17f+5*it; drawLine(Color(0xff12273b),Offset(-6f,v),Offset(6f,v),2f) }
                        }
                    }
                    antenna(129f,162f,-9f); antenna(206f,148f,0f); antenna(283f,162f,9f)
                    drawPath(face,front); drawPath(face,Color(0xff69b3df),style=Stroke(1f))
                    drawPath(top,lid); drawPath(top,Color(0xffbce6ff),style=Stroke(.8f))
                    repeat(11) { i ->
                        val inset=i*4.3f
                        drawLine(Color(0xff0c2136),Offset(111+inset,181f),Offset(127+inset,163f),2f,StrokeCap.Round)
                        drawLine(Color(0xff0c2136),Offset(301-inset,181f),Offset(285-inset,163f),2f,StrokeCap.Round)
                    }
                    drawLine(ray,Offset(94f,193f),Offset(318f,193f),1.7f)
                    repeat(8) { i -> drawRoundRect(if(i==5||i==6) Color(0xff31526c) else Color(0xff6ef0ff),Offset(158f+13*i,201f),Size(5f,3.2f),CornerRadius(1.6f),alpha=if(i==2) spark else 1f) }
                    translate(206f,169f) { scale(1f,.54f,Offset.Zero) { drawPath(wifi,Color(0xffabc9de),style=Stroke(3f,cap=StrokeCap.Round)) } }
                }
            } }
        }
    })
}
