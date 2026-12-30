package com.qusay.netiscontroller.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.qusay.netiscontroller.ui.screens.pulseRim
import com.qusay.netiscontroller.ui.theme.NightBackground

private val overlayShape = RoundedCornerShape(20.dp)

@Composable internal fun Modifier.pulseGlassSurface(radius: Dp): Modifier =
    pulseGlassSurface(RoundedCornerShape(radius))

@Composable internal fun Modifier.pulseGlassSurface(shape: RoundedCornerShape): Modifier =
    clip(shape).pulseGlassPaint(shape)

/** For a container that already clips to its shape before applying interaction modifiers. */
@Composable internal fun Modifier.pulseGlassPaint(shape: RoundedCornerShape): Modifier {
    val c = MaterialTheme.colorScheme
    val tint = if (c.background == NightBackground) listOf(Color(0xe0152538), Color(0xd6111e2f))
    else listOf(c.surface.copy(alpha = .98f), c.surface.copy(alpha = .83f))
    return pulseRim(shape, c.outlineVariant).background(Brush.linearGradient(tint), shape)
}

@Composable internal fun PulseDropdownPopup(expanded: Boolean, onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit) {
    if (!expanded) return
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val direction = LocalLayoutDirection.current
    val gap = with(LocalDensity.current) { 5.dp.roundToPx() }
    val positioner = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
                layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val x = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.left else anchorBounds.right - popupContentSize.width
                val below = anchorBounds.bottom + gap
                val above = anchorBounds.top - gap - popupContentSize.height
                val maxY = (windowSize.height - popupContentSize.height - gap).coerceAtLeast(gap)
                return IntOffset(x.coerceIn(gap, (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap)),
                    (if (below <= maxY) below else above).coerceIn(gap, maxY))
            }
        }
    }
    Popup(positioner, onDismissRequest, PopupProperties(focusable = true)) {
        CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides configuration,
            LocalLayoutDirection provides direction) {
            // Clip the viewport, not each option, so the first and last rows follow the glass rim.
            Column(Modifier.width(220.dp).heightIn(max = 320.dp).pulseGlassSurface(overlayShape)
                .verticalScroll(rememberScrollState()).selectableGroup(), content = content)
        }
    }
}

@Composable internal fun PulsePopupOption(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp)
        .background(if (selected) c.primary.copy(alpha = .16f) else Color.Transparent)
        .selectable(selected, interactionSource = remember { MutableInteractionSource() },
            indication = PulsePressIndication, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = c.primary)
        }
        Text(label, Modifier.weight(1f), color = c.onSurface, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun PulseGlassDialog(onDismissRequest: () -> Unit,
     confirmButton: @Composable () -> Unit, dismissButton: (@Composable () -> Unit)? = null,
     icon: (@Composable () -> Unit)? = null, title: (@Composable () -> Unit)? = null,
     flushBody: Boolean = false, wide: Boolean = false, scrollBody: Boolean = true,
      acceptsTextInput: Boolean = false, text: (@Composable () -> Unit)? = null) {
      val c = MaterialTheme.colorScheme
      val context = LocalContext.current
      val configuration = LocalConfiguration.current
      val direction = LocalLayoutDirection.current
     Dialog(onDismissRequest, properties = DialogProperties(
         usePlatformDefaultWidth = !wide && !acceptsTextInput,
         decorFitsSystemWindows = !acceptsTextInput,
         dismissOnClickOutside = !acceptsTextInput,
     )) {
          // A dialog has its own Android window. Use the caller's locale from the first composition.
          CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides configuration,
              LocalLayoutDirection provides direction, LocalContentColor provides c.onSurface) {
             val heading: @Composable () -> Unit = {
                 if (icon != null || title != null) {
                     Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                         horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                         icon?.invoke()
                         if (title != null) ProvideTextStyle(MaterialTheme.typography.headlineSmall, title)
                     }
                 }
             }
             val panel: @Composable (Modifier) -> Unit = { frame ->
                 Column(frame.fillMaxWidth().pulseGlassSurface(overlayShape).padding(vertical = 18.dp),
                     verticalArrangement = Arrangement.spacedBy(12.dp)) {
                     if (!acceptsTextInput || text == null) heading()
                     if (text != null) {
                         val scroll = if (scrollBody) Modifier.verticalScroll(rememberScrollState()) else Modifier
                         Column(Modifier.weight(1f, fill = false).fillMaxWidth().then(scroll),
                             verticalArrangement = Arrangement.spacedBy(12.dp)) {
                             if (acceptsTextInput) heading()
                             Column(Modifier.fillMaxWidth().padding(horizontal = if (flushBody) 0.dp else 18.dp)) {
                                 ProvideTextStyle(MaterialTheme.typography.bodyMedium, text)
                             }
                         }
                     }
                     // Reserve the footer's height before measuring the scrollable body.
                     FlowRow(Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                         horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                         dismissButton?.invoke()
                         confirmButton()
                     }
                 }
             }
             if (acceptsTextInput) {
                 Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                     Box(Modifier.matchParentSize().pointerInput(onDismissRequest) {
                         detectTapGestures { onDismissRequest() }
                     })
                     Box(Modifier.fillMaxSize().imePadding().safeDrawingPadding()
                         .padding(horizontal = if (wide) 12.dp else 24.dp, vertical = 8.dp),
                         contentAlignment = Alignment.Center) {
                         panel(Modifier.widthIn(max = 400.dp).pointerInput(Unit) {
                             // Blank space inside the panel must not click through to the backdrop.
                             awaitPointerEventScope { while (true) awaitPointerEvent() }
                         })
                     }
                 }
             } else {
                 panel(if (wide) Modifier.padding(horizontal = 12.dp).widthIn(max = 400.dp) else Modifier)
             }
         }
    }
}
