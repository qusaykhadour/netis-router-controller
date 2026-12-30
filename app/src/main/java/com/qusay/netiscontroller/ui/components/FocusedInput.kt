package com.qusay.netiscontroller.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.bringFocusedInputIntoView(): Modifier {
    var focused by remember { mutableStateOf(false) }
    return bringInputIntoViewWhen(focused).onFocusChanged { focused = it.hasFocus }
}

/** Native AndroidView inputs report focus through their View callback instead. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun Modifier.bringInputIntoViewWhen(focused: Boolean): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val ime = WindowInsets.ime
    val target = WindowInsets.imeAnimationTarget
    val density = LocalDensity.current
    LaunchedEffect(focused, ime, target, density) {
        if (!focused) return@LaunchedEffect
        relocateFocusedInput(
            frames = snapshotFlow { ImeFrame(ime.getBottom(density), target.getBottom(density)) },
            // Let the final inset layout reach scroll parents before relocating the input.
            awaitLayout = { withFrameNanos { } },
            bringIntoView = { requester.bringIntoView() },
        )
    }
    return bringIntoViewRequester(requester)
}
