package com.qusay.netiscontroller.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** Use once per Android window: the activity and each window-backed dialog have separate insets. */
@Composable
internal fun ImeViewport(
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    // imePadding reads and consumes the animated insets in layout, not composition.
    Box(Modifier.fillMaxSize().imePadding().then(modifier), contentAlignment, content = content)
}
