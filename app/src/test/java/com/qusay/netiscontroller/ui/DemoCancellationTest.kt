package com.qusay.netiscontroller.ui

import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.AppTheme
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.BaseInfo
import com.qusay.netiscontroller.data.router.RouterState
import com.qusay.netiscontroller.data.security.BiometricRouterHint
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.ui.demo.DemoRouterFixtures
import com.qusay.netiscontroller.ui.demo.DemoStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DemoCancellationTest : DemoModeFixture() {
    @Test
    fun `queued and late appearance actions cannot write during preview`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testScheduler.runCurrent()
        val initial = prefs.settings.first()
        vm.setAppTheme(AppTheme.DARK)
        vm.enterDemo()
        testScheduler.runCurrent()
        vm.setAppLanguage(AppLanguage.ARABIC)
        vm.setAppTheme(AppTheme.LIGHT)
        vm.syncAppLanguage()
        testScheduler.runCurrent()
        assertEquals(initial, prefs.settings.first())
        vm.exitDemo()
        vm.setAppTheme(AppTheme.DARK)
        testScheduler.runCurrent()
        assertEquals(AppTheme.DARK, prefs.settings.first().appearance.theme)
    }

    @Test
    fun `cancelled poll ignores an adapter returning a late failure and allows a fresh poll`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testScheduler.runCurrent()
        val initial = repository.state.value
        val reads = snapshotCalls
        beforeStateResult = { try { awaitCancellation() } catch (_: CancellationException) { } }
        vm.refreshNow()
        testScheduler.runCurrent()
        assertTrue(repository.state.value.isRefreshing)
        vm.enterDemo()
        testScheduler.runCurrent()
        assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
        assertEquals(initial, repository.state.value)
        assertEquals(reads, snapshotCalls)
        vm.exitDemo()
        beforeStateResult = {}
        assertTrue(vm.pollOnce() is RefreshResult.Failed)
        assertEquals(1, repository.state.value.consecutiveFailures)
        assertEquals(listOf("state", "state"), calls)
    }

    @Test fun `cancelled bootstrap does not publish a late discovered router`() = checkLateDiscovery(manual = false)
    @Test fun `cancelled manual connect does not publish a late discovered router`() = checkLateDiscovery(manual = true)

    @Test fun `pending manual connect keeps the saved hint on its original router`() = runTest(testDispatcher) {
        val saved = BiometricRouterHint("admin@192.168.1.1/saved", "192.168.1.1", "WF2409E")
        biometricRouterHints.hint = saved
        val reply = CompletableDeferred<Unit>()
        beforeBaseResult = { reply.await() }
        discoveredBase = BaseInfo(DemoRouterFixtures.identity.copy(passwdRaw = "0"), true, emptyList())
        val vm = createViewModel()
        vm.connectToHost("192.168.1.10")
        testScheduler.runCurrent()
        assertEquals(saved.lastRouterAddress, vm.uiState.value.detectedHost)
        assertEquals(saved.lastRouterModel, vm.uiState.value.detectedModel)
        assertEquals(saved.lastBiometricRouterKey, vm.uiState.value.passwordManagerId)

        reply.complete(Unit)
        testScheduler.runCurrent()
        assertEquals("192.168.1.10", vm.uiState.value.detectedHost)
        assertNull(vm.uiState.value.passwordManagerId)
    }

    private fun checkLateDiscovery(manual: Boolean) = runTest(testDispatcher) {
        val host = "192.168.1.10"
        prefs.setPreferredHost(host)
        prefs.setRememberPassword(true)
        credentials.saved = "sentinel"
        val initial = prefs.settings.first()
        discoveredBase = BaseInfo(DemoRouterFixtures.identity.copy(passwdRaw = "0"), true, emptyList())
        var writing = false
        afterPreferenceWrite = {
            writing = true
            try { awaitCancellation() } catch (_: CancellationException) { } // Late storage acknowledgement.
        }
        val vm = createViewModel(runDiscovery = { if (!manual) repository.start() })
        if (manual) vm.connectToHost(host)
        testScheduler.runCurrent()
        assertTrue(writing)
        vm.enterDemo()
        testScheduler.runCurrent()
        assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
        vm.exitDemo()
        testScheduler.runCurrent()
        assertEquals(AuthState.LoggedOut, session.authState.value)
        assertNull(repository.discovered.value)
        assertNull(vm.uiState.value.detectedHost)
        assertEquals(initial, prefs.settings.first())
        assertEquals("sentinel", credentials.saved)
        assertEquals(listOf("base"), calls)
        afterPreferenceWrite = {}
        if (manual) vm.connectToHost(host) else vm.retry()
        testScheduler.runCurrent()
        assertTrue(session.authState.value is AuthState.NeedsInitialPassword)
        assertEquals(host, vm.uiState.value.detectedHost)
        assertEquals(listOf("base", "base"), calls)
    }

    @Test fun `preview returns the existing account hint without reopening the vault`() = runTest(testDispatcher) {
        val vm = createViewModel()
        val lookup = vm.passwordLookup
        fun forbidden(): Nothing = error("Unexpected vault probe")
        assertFalse(lookup.vaultHint(null) { forbidden() })
        assertTrue(lookup.vaultHint("first") { it == "first" })
        repeat(2) {
            vm.enterDemo()
            assertFalse(lookup.vaultHint("first") { forbidden() })
            testScheduler.runCurrent()
            assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
            assertFalse(lookup.vaultHint("first") { forbidden() })
            vm.exitDemo()
            assertTrue(lookup.vaultHint("first") { forbidden() })
        }
        // A normal subsequent form must observe the current live store again.
        var probes = 0
        assertFalse(lookup.vaultHint("first") { probes++; false })
        assertEquals(1, probes)
        assertTrue(calls.isEmpty())
    }

    @Test fun `withdrawal and changed accounts cannot transfer a vault hint`() = runTest(testDispatcher) {
        val vm = createViewModel()
        val lookup = vm.passwordLookup
        assertTrue(lookup.vaultHint("first") { true })
        vm.enterDemo()
        vm.exitDemo()
        testScheduler.runCurrent()
        assertEquals(DemoStage.LIVE, vm.demoStage.value)
        assertFalse(lookup.vaultHint("second") { error("Probe on withdrawal") })
        vm.enterDemo()
        testScheduler.runCurrent()
        vm.exitDemo()
        assertFalse(lookup.vaultHint("first") { error("Stale hint on exit") })
        assertTrue(lookup.vaultHint("second") { it == "second" })
    }

    @Test fun `credential lookup excludes login and preview through old screen cleanup`() = runTest(testDispatcher) {
        val vm = createViewModel()
        val oldScreen = CoroutineScope(testDispatcher)
        val finish = CompletableDeferred<Unit>()
        try {
            vm.passwordLookup.launch(oldScreen) {
                try { awaitCancellation() } finally { withContext(NonCancellable) { finish.await() } }
            }
            vm.enterDemo()
            vm.login("unused")
            testScheduler.runCurrent()
            assertTrue(vm.passwordLookup.busy)
            assertEquals(DemoStage.LIVE, vm.demoStage.value)
            oldScreen.cancel()
            testScheduler.runCurrent()
            val recreated = createViewModel()
            recreated.passwordLookup.launch(this) { error("Overlapping prompt") }
            recreated.enterDemo()
            testScheduler.runCurrent()
            assertEquals(DemoStage.LIVE, recreated.demoStage.value)
        } finally {
            oldScreen.cancel()
            finish.complete(Unit)
        }
        testScheduler.runCurrent()
        assertFalse(vm.passwordLookup.busy)
        vm.enterDemo()
        vm.passwordLookup.launch(this) { error("Prompt during drain") }
        testScheduler.runCurrent()
        assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
        vm.passwordLookup.launch(this) { error("Prompt during preview") }
        vm.exitDemo()
        vm.passwordLookup.launch(oldScreen) { error("Disposed picker callback") }
        assertTrue(calls.isEmpty())
    }

    @Test fun `explicit login after exit uses the live session and denies reentry`() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onLiveSessionPresented()
        assertFalse(vm.retainPulseResults)
        credentials.saved = "sentinel"
        vm.enterDemo()
        testScheduler.runCurrent()
        vm.exitDemo()
        testScheduler.runCurrent()
        assertEquals("sentinel", credentials.saved)
        assertTrue(calls.isEmpty())
        val identity = DemoRouterFixtures.identity.copy(passwdRaw = "1")
        discoveredBase = BaseInfo(identity, true, emptyList())
        verifiedState = RouterState(identity, 1L, true, null, null, null, null, null, null, null,
            0, emptyList(), false, 0, emptyList(), emptyList(), null)
        vm.connectToHost("192.168.1.10")
        testScheduler.runCurrent()
        vm.login("unused")
        vm.uiState.first { it.auth is AuthState.LoggedIn && !it.isLoggingIn }
        vm.onLiveSessionPresented()
        assertEquals(listOf("base", "login", "state", "state"), calls.take(4))
        vm.enterDemo()
        testScheduler.runCurrent()
        assertEquals(DemoStage.LIVE, vm.demoStage.value)
        vm.logout(false)
        testScheduler.runCurrent()
        assertEquals(AuthState.LoggedOut, session.authState.value)
        // A verified password change can report its result just after real logout.
        assertTrue(vm.retainPulseResults)
        vm.enterDemo()
        testScheduler.runCurrent()
        assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
        vm.onLiveSessionPresented()
        vm.exitDemo()
        assertFalse(vm.retainPulseResults)
    }
}
