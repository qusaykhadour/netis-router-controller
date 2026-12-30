package com.qusay.netiscontroller.ui.components

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImeRelocationTest {
    @Test
    fun openingAndClosingOnlyRelocateAfterTheOpenLayoutFrame() = runTest {
        val insets = MutableStateFlow(ImeFrame(0, 0))
        var requests = 0
        val focus = launch {
            relocateFocusedInput(insets, awaitLayout = { kotlinx.coroutines.delay(8) }) { requests++ }
        }
        runCurrent()
        advanceTimeBy(32)
        insets.value = ImeFrame(0, 280)
        runCurrent()
        insets.value = ImeFrame(120, 280)
        runCurrent()
        advanceTimeBy(200)
        assertEquals(0, requests)

        insets.value = ImeFrame(280, 280)
        runCurrent()
        assertEquals(0, requests)
        advanceTimeBy(8)
        runCurrent()
        assertEquals(1, requests)

        insets.value = ImeFrame(160, 0)
        runCurrent()
        insets.value = ImeFrame(0, 0)
        runCurrent()
        advanceTimeBy(200)
        assertEquals(1, requests)

        insets.value = ImeFrame(280, 280)
        runCurrent()
        advanceTimeBy(8)
        runCurrent()
        assertEquals(2, requests)
        focus.cancel()
    }

    @Test
    fun hardwareKeyboardGetsOneFallbackAndLosingFocusCancelsPendingWork() = runTest {
        var requests = 0
        val insets = MutableStateFlow(ImeFrame(0, 0))
        val focus = launch { relocateFocusedInput(insets, awaitLayout = {}) { requests++ } }
        runCurrent()
        advanceTimeBy(100)
        assertEquals(0, requests)
        advanceTimeBy(200)
        assertEquals(1, requests)
        focus.cancel()

        val nextFocus = launch { relocateFocusedInput(insets, awaitLayout = {}) { requests++ } }
        runCurrent()
        nextFocus.cancel()
        advanceTimeBy(300)
        assertEquals(1, requests)
    }
}
