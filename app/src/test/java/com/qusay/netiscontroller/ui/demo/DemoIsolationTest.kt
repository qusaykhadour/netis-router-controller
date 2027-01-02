package com.qusay.netiscontroller.ui.demo

import com.qusay.netiscontroller.platform.LiveWorkGate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DemoIsolationTest {
    @Test fun `routing constructs live dependencies only outside the drain and preview branches`() {
        val visits = mutableListOf<String?>()
        for (stage in listOf(DemoStage.ENTERING, DemoStage.ACTIVE)) {
            stage.route(live = { error("Live UI factory was evaluated") }) { visits += it?.repository?.dashboard?.model }
        }
        DemoStage.LIVE.route(live = { visits += "login" }) { error("Preview leaked into login") }
        assertEquals(listOf(null, "WF2409E", "login"), visits)
    }

    @Test fun `a disposed live screen cannot detach ongoing cleanup from the entry barrier`() = runTest {
        val gate = LiveWorkGate()
        val release = CompletableDeferred<Unit>()
        val cleaning = CompletableDeferred<Unit>()
        val screen = launch {
            gate.whileLive(Unit) {
                try { awaitCancellation() } finally {
                    withContext(NonCancellable) { cleaning.complete(Unit); release.await() }
                }
            }
        }
        runCurrent()
        screen.cancel()
        runCurrent()
        assertTrue(cleaning.isCompleted)
        val preview = launch { gate.pause(this@DemoIsolationTest).joinAll() }
        runCurrent()
        try {
            assertFalse(preview.isCompleted)
        } finally {
            release.complete(Unit)
        }
        runCurrent()
        assertTrue(screen.isCompleted && preview.isCompleted)
    }
}
