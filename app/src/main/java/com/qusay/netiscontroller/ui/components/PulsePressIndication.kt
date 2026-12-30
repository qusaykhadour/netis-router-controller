package com.qusay.netiscontroller.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationInstance
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Fills the whole hit area at once. The ancestor's glass outline clips the corners. */
internal object PulsePressIndication : Indication {
    @Composable
    override fun rememberUpdatedInstance(interactionSource: InteractionSource): IndicationInstance {
        val tint = rememberUpdatedState(MaterialTheme.colorScheme.primary)
        val focused = interactionSource.collectIsFocusedAsState()
        val hovered = interactionSource.collectIsHoveredAsState()
        val pressAlpha = remember(interactionSource) { Animatable(0f) }

        LaunchedEffect(interactionSource) {
            val active = mutableSetOf<PressInteraction.Press>()
            var fade: Job? = null
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        active += interaction
                        fade?.cancel()
                        pressAlpha.snapTo(.20f)
                    }
                    is PressInteraction.Release -> {
                        if (active.remove(interaction.press) && active.isEmpty()) {
                            fade = launch {
                                // A quick tap in a scrollable container may emit press and release together.
                                delay(55)
                                pressAlpha.animateTo(0f, tween(140))
                            }
                        }
                    }
                    is PressInteraction.Cancel -> {
                        if (active.remove(interaction.press) && active.isEmpty()) pressAlpha.snapTo(0f)
                    }
                    else -> Unit
                }
            }
        }
        return remember(pressAlpha, focused, hovered) {
            object : IndicationInstance {
                override fun ContentDrawScope.drawIndication() {
                    val restingAlpha = when {
                        focused.value -> .15f
                        hovered.value -> .08f
                        else -> 0f
                    }
                    val alpha = maxOf(pressAlpha.value, restingAlpha)
                    if (alpha > 0f) drawRect(tint.value.copy(alpha = alpha))
                    drawContent()
                }
            }
        }
    }
}
