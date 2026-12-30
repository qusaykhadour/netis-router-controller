package com.qusay.netiscontroller.ui.screens

import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The rim supplies the glow without drawing an elevated rectangle outside the outline. */
internal fun Modifier.pulseOutline(shape: Shape, rim: Color): Modifier =
    clip(shape).pulseRim(shape, rim)

internal fun Modifier.pulseRim(shape: Shape, rim: Color): Modifier =
    border(1.dp, Brush.verticalGradient(listOf(rim, rim.copy(alpha = rim.alpha * .55f), rim)), shape)

internal val PulseScrollBottomPadding = 64.dp

/** Keep the mask outside the moving content and inside the screen's insets. */
@Composable
internal fun Modifier.pulseVerticalScroll(
    state: ScrollState = rememberScrollState(),
): Modifier = pulseScrollEdges(state).verticalScroll(state)

@Composable
internal fun Modifier.pulseScrollEdges(state: ScrollState, blur: Boolean = true): Modifier = pulseScrollFade(
    distanceFromTop = { state.value.toFloat() },
    distanceFromBottom = {
        val max = state.maxValue
        if (max == Int.MAX_VALUE) 0f else (max - state.value).toFloat()
    },
    blur = blur,
)

@Composable
internal fun Modifier.pulseLazyScrollFade(state: LazyListState): Modifier = pulseScrollFade(
    distanceFromTop = {
        if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat()
        else Float.POSITIVE_INFINITY
    },
    distanceFromBottom = {
        val layout = state.layoutInfo
        val last = layout.visibleItemsInfo.lastOrNull()
        when {
            !state.canScrollForward || last == null -> 0f
            last.index < layout.totalItemsCount - 1 -> Float.POSITIVE_INFINITY
            else -> (last.offset + last.size + layout.afterContentPadding - layout.viewportEndOffset).toFloat()
        }
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Modifier.pulseScrollFade(
    distanceFromTop: () -> Float,
    distanceFromBottom: () -> Float,
    blur: Boolean = true,
): Modifier {
    val tint = MaterialTheme.colorScheme.background
    val ime = WindowInsets.ime
    val target = WindowInsets.imeAnimationTarget
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val edge = minOf(40.dp.toPx(), size.height / 6f)
        val bottom = size.height - edge
        val band = Size(size.width, edge)
        val bottomOffset = Offset(0f, bottom)
        val topScrim = Brush.verticalGradient(listOf(tint.copy(alpha = .22f), tint.copy(alpha = 0f)), 0f, edge)
        val bottomScrim = Brush.verticalGradient(listOf(tint.copy(alpha = 0f), tint.copy(alpha = .22f)), bottom, size.height)
        val falloff = listOf(Color.Black, Color.Black.copy(alpha = .84f), Color.Black.copy(alpha = .45f),
            Color.Black.copy(alpha = .12f), Color.Transparent)
        val topFade = Brush.verticalGradient(falloff, 0f, edge)
        val bottomFade = Brush.verticalGradient(falloff.asReversed(), bottom, size.height)
        val capture = if (blur && Build.VERSION.SDK_INT >= 31 && edge > 0f && size.width > 0f) {
            val width = size.width.roundToInt()
            val height = size.height.roundToInt()
            val radius = 7.dp.toPx()
            lazy(LazyThreadSafetyMode.NONE) { PulseBlur(width, height, edge, radius) }
        } else null
        onDrawWithContent {
            val top = if (edge > 0f) (distanceFromTop() / edge).coerceIn(0f, 1f) else 0f
            val end = if (edge > 0f) (distanceFromBottom() / edge).coerceIn(0f, 1f) else 0f
            // Keep the fade, but avoid rebuilding and recording blur layers during IME resize.
            if (Build.VERSION.SDK_INT >= 31 && capture != null && (top > 0f || end > 0f) &&
                ime.getBottom(this) == target.getBottom(this) &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                capture.value.draw(this, top, end)
            } else {
                drawContent()
            }
            if (top > 0f) {
                drawRect(topScrim, size = band, alpha = top)
                drawRect(topFade, size = band, alpha = top, blendMode = BlendMode.DstOut)
            }
            if (end > 0f) {
                drawRect(bottomScrim, topLeft = bottomOffset, size = band, alpha = end)
                drawRect(bottomFade, topLeft = bottomOffset, size = band, alpha = end, blendMode = BlendMode.DstOut)
            }
        }
    }
}

@RequiresApi(31)
private class PulseBlur(width: Int, height: Int, private val edge: Float, radius: Float) {
    private val scene = RenderNode("Pulse viewport").apply { setPosition(0, 0, width, height) }
    private val frost = RenderNode("Pulse edge blur").apply {
        setPosition(0, 0, width, height)
        setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
    }
    private val maskPaint = Paint()
    private val topMask = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), 0f, edge)
    private val bottomMask = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), height - edge, height.toFloat())

    fun draw(scope: ContentDrawScope, topStrength: Float, bottomStrength: Float) = with(scope) {
        val original = drawContext.canvas
        val recording = scene.beginRecording()
        try {
            drawContext.canvas = Canvas(recording)
            drawContent()
        } finally {
            drawContext.canvas = original
            scene.endRecording()
        }
        original.nativeCanvas.drawRenderNode(scene)
        val blurred = frost.beginRecording()
        try {
            blurred.drawRenderNode(scene)
        } finally {
            frost.endRecording()
        }

        fun edgeBand(top: Float, bottom: Float, mask: Brush, strength: Float) {
            if (strength <= 0f) return
            clipRect(top = top, bottom = bottom) {
                maskPaint.alpha = strength
                original.saveLayer(Rect(0f, top, size.width, bottom), maskPaint)
                try {
                    original.nativeCanvas.drawRenderNode(frost)
                    drawRect(mask, topLeft = Offset(0f, top), size = Size(size.width, bottom - top), blendMode = BlendMode.DstIn)
                } finally {
                    original.restore()
                }
            }
        }
        edgeBand(0f, edge, topMask, topStrength)
        edgeBand(size.height - edge, size.height, bottomMask, bottomStrength)
    }
}
