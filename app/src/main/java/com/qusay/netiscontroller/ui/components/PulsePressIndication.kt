package com.qusay.netiscontroller.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import com.qusay.netiscontroller.ui.theme.LocalPulseColors
import com.qusay.netiscontroller.ui.theme.netisColorScheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Fills the whole hit area at once. The ancestor's glass outline clips the corners. */
internal object PulsePressIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PulsePressNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = -1
}

private class PulsePressNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val pressAlpha = Animatable(0f)
    private var isFocused = false
    private var isHovered = false

    override fun onAttach() {
        coroutineScope.launch {
            val activePresses = mutableSetOf<PressInteraction.Press>()
            val activeFocuses = mutableSetOf<FocusInteraction.Focus>()
            val activeHovers = mutableSetOf<HoverInteraction.Enter>()
            var fade: Job? = null
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        activePresses += interaction
                        fade?.cancel()
                        pressAlpha.snapTo(.20f)
                        invalidateDraw()
                    }
                    is PressInteraction.Release -> {
                        if (activePresses.remove(interaction.press) && activePresses.isEmpty()) {
                            fade = launch {
                                // A quick tap in a scrollable container may emit press and release together.
                                delay(55)
                                pressAlpha.animateTo(0f, tween(140))
                            }
                        }
                    }
                    is PressInteraction.Cancel -> {
                        if (activePresses.remove(interaction.press) && activePresses.isEmpty()) {
                            pressAlpha.snapTo(0f)
                            invalidateDraw()
                        }
                    }
                    is FocusInteraction.Focus -> {
                        activeFocuses += interaction
                        if (!isFocused) {
                            isFocused = true
                            invalidateDraw()
                        }
                    }
                    is FocusInteraction.Unfocus -> {
                        activeFocuses.remove(interaction.focus)
                        val nowFocused = activeFocuses.isNotEmpty()
                        if (isFocused != nowFocused) {
                            isFocused = nowFocused
                            invalidateDraw()
                        }
                    }
                    is HoverInteraction.Enter -> {
                        activeHovers += interaction
                        if (!isHovered) {
                            isHovered = true
                            invalidateDraw()
                        }
                    }
                    is HoverInteraction.Exit -> {
                        activeHovers.remove(interaction.enter)
                        val nowHovered = activeHovers.isNotEmpty()
                        if (isHovered != nowHovered) {
                            isHovered = nowHovered
                            invalidateDraw()
                        }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val restingAlpha = when {
            isFocused -> .15f
            isHovered -> .08f
            else -> 0f
        }
        val alpha = maxOf(pressAlpha.value, restingAlpha)
        if (alpha > 0f) {
            val tint = netisColorScheme(currentValueOf(LocalPulseColors).isDark).primary
            drawRect(tint.copy(alpha = alpha))
        }
        drawContent()
    }
}
