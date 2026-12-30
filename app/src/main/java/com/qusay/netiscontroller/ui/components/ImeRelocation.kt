package com.qusay.netiscontroller.ui.components

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

internal data class ImeFrame(val currentBottom: Int, val targetBottom: Int)

private const val HardwareKeyboardGraceMs = 160L

/** The caller owns one collection per focused input and cancels it when focus is lost. */
internal suspend fun relocateFocusedInput(
    frames: Flow<ImeFrame>,
    awaitLayout: suspend () -> Unit,
    bringIntoView: suspend () -> Unit,
) {
    var relocated = false
    frames.collectLatest { (current, target) ->
        if (current != target) return@collectLatest
        if (current == 0) {
            if (relocated) return@collectLatest // Closing the IME must not scroll the page.
            delay(HardwareKeyboardGraceMs) // Focus can predate the IME animation target.
        }
        awaitLayout()
        relocated = true
        bringIntoView()
    }
}
