package com.qusay.netiscontroller.ui

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.qusay.netiscontroller.data.local.RouterSnapshotDao
import com.qusay.netiscontroller.data.local.RouterSnapshotEntity
import com.qusay.netiscontroller.data.repository.FakeRouterSnapshotDao
import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.BaseInfo
import com.qusay.netiscontroller.data.router.FilterData
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.data.router.RouterState
import com.qusay.netiscontroller.domain.model.RefreshResult
import com.qusay.netiscontroller.domain.model.ConnectionStatus
import com.qusay.netiscontroller.ui.demo.DemoRouterFixtures
import com.qusay.netiscontroller.ui.demo.DemoStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
abstract class DemoModeFixture : AppViewModelFixture() {
    protected val calls = mutableListOf<String>()
    protected var beforeBaseResult: suspend () -> Unit = {}
    protected var beforeStateResult: suspend () -> Unit = {}
    protected var beforeFilterResult: suspend () -> Unit = {}
    protected var filterResult: FilterData? = null
    protected var afterPreferenceWrite: suspend () -> Unit = {}
    protected var discoveredBase: BaseInfo? = null
    protected var verifiedState: RouterState? = null
    protected var snapshotCalls = 0

    override fun preferenceStore(): DataStore<Preferences> {
        val memory = super.preferenceStore()
        return object : DataStore<Preferences> by memory {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                memory.updateData(transform).also { afterPreferenceWrite() }
        }
    }

    // Fail closed: even a regression in the guards cannot reach a real router.
    override fun routerApi(client: NetisCgiClient): RouterApi = object : RouterApi {
        private fun reject(operation: String): ApiResult.Failure {
            calls += operation
            return ApiResult.Failure(ApiFailure.RejectedHost)
        }

        override suspend fun readBase(): ApiResult<BaseInfo> {
            calls += "base"
            beforeBaseResult()
            return discoveredBase?.let { ApiResult.Success(it) } ?: ApiResult.Failure(ApiFailure.RejectedHost)
        }
        override suspend fun login(password: String): ApiResult<Unit> {
            if (verifiedState == null) return reject("login")
            calls += "login"
            return ApiResult.Success(Unit)
        }
        override suspend fun readRouterState(): ApiResult<RouterState> {
            calls += "state"
            beforeStateResult()
            return verifiedState?.let { ApiResult.Success(it) } ?: ApiResult.Failure(ApiFailure.RejectedHost)
        }
        override suspend fun readRouterInfo() = reject("info")
        override suspend fun readWlan() = reject("wlan")
        override suspend fun readWanLan() = reject("wanLan")
        override suspend fun readTime() = reject("time")
        override suspend fun readFilter(): ApiResult<FilterData> {
            val filter = filterResult ?: return reject("filter")
            calls += "filter"
            beforeFilterResult()
            return ApiResult.Success(filter)
        }
        override suspend fun readQos() = reject("qos")
        override suspend fun readSysLog() = reject("sysLog")
    }

    override fun snapshotDao(): RouterSnapshotDao = object : RouterSnapshotDao {
        private val fake = FakeRouterSnapshotDao()
        override fun observe(key: String) = fake.observe(key).also { snapshotCalls++ }
        override suspend fun get(key: String) = fake.get(key).also { snapshotCalls++ }
        override suspend fun put(entity: RouterSnapshotEntity) = fake.put(entity).also { snapshotCalls++ }
        override suspend fun clear() = fake.clear().also { snapshotCalls++ }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DemoModeTest : DemoModeFixture() {
    @Test
    fun `independent worker is drained and no new work or vault removal can start`() = runTest(testDispatcher) {
        val vm = createViewModel()
        val cleanup = CompletableDeferred<Unit>()
        val work = async {
            workGate.whileLive(false) {
                try { awaitCancellation() } finally { withContext(NonCancellable) { cleanup.await() } }
            }
        }
        testScheduler.runCurrent()
        vm.enterDemo()
        testScheduler.runCurrent()
        assertEquals(DemoStage.ENTERING, vm.demoStage.value)
        assertFalse(workGate.whileLive(false) { error("Worker during transition") })
        cleanup.complete(Unit)
        testScheduler.runCurrent()
        assertFalse(work.await())
        assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
        assertFalse(workGate.whileLive(false) { error("Worker during preview") })
        vm.logout(true) { error("Vault must not be cleared") }
        vm.exitDemo()
        testScheduler.runCurrent()
        assertTrue(workGate.whileLive(false) { true })
        vm.enterDemo()
        testScheduler.runCurrent()
        viewModelStore.clear()
        assertTrue(workGate.whileLive(false) { true })
    }

    @Test
    fun `entry exposes only sample data and exit removes it without authenticating`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testScheduler.runCurrent()
        val real = vm.uiState.value
        assertNull(vm.demoStage.value.sample)
        vm.enterDemo()
        testScheduler.runCurrent()
        val sample = requireNotNull(vm.demoStage.value.sample)
        assertEquals(ConnectionStatus.CONNECTED, sample.repository.connection)
        assertEquals(DemoRouterFixtures.HOST, sample.repository.dashboard?.lanIp)
        assertEquals(5, sample.devices.size)
        assertEquals(7, sample.weekUsage.buckets.size)
        assertTrue(sample.todayUsage.estimatedBytes > 0)
        assertEquals(AuthState.LoggedOut, session.authState.value)
        assertEquals(real, vm.uiState.value)
        vm.exitDemo()
        testScheduler.runCurrent()
        assertNull(vm.demoStage.value.sample)
        assertEquals(real, vm.uiState.value)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `demo blocks live callbacks and exit waits for an explicit user action`() = runTest(testDispatcher) {
        val events = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        var checks = 0
        var discoveries = 0
        credentials.saved = "sentinel"
        prefs.setRememberPassword(true)
        val vm = createViewModel({ events }, { checks++; true }, { discoveries++ })
        testScheduler.runCurrent()
        events.emit(Unit)
        testScheduler.runCurrent()
        assertEquals(1, checks)
        assertEquals(2, discoveries)
        val initialReads = snapshotCalls
        assertTrue(initialReads > 0)
        val live = vm.uiState.value
        assertEquals(AuthState.LoggedOut, live.auth)

        vm.enterDemo()
        testScheduler.runCurrent()
        assertTrue(vm.demoActive.value)
        vm.enterDemo()
        vm.login("unused", passwordManagerId = "test-target", fromBiometricVault = true)
        vm.connectToHost("192.168.1.1")
        vm.connectToHost("invalid")
        vm.logout(clearSavedPassword = true)
        vm.refreshNow()
        vm.retry()
        assertEquals(RefreshResult.Busy, vm.pollOnce())
        events.emit(Unit)
        testScheduler.runCurrent()
        assertTrue(vm.demoActive.value)
        assertEquals(live, vm.uiState.value)
        assertEquals(AuthState.LoggedOut, session.authState.value)

        events.emit(Unit) // A buffered network event must not restart discovery on exit.
        vm.exitDemo()
        vm.exitDemo()
        testScheduler.runCurrent()
        assertFalse(vm.demoActive.value)
        assertEquals(live, vm.uiState.value)
        assertEquals(1, checks)
        assertEquals(2, discoveries)
        assertEquals(emptyList<String>(), calls)
        assertEquals(initialReads, snapshotCalls)
        assertTrue(prefs.settings.first().rememberPassword)
        assertEquals("sentinel", credentials.saved)

        vm.retry()
        testScheduler.runCurrent()
        assertEquals(3, discoveries)
        events.emit(Unit)
        testScheduler.runCurrent()
        assertEquals(4, discoveries)
        vm.connectToHost("192.168.1.1")
        testScheduler.runCurrent()
        assertEquals(listOf("base"), calls)
        assertTrue(vm.pollOnce() is RefreshResult.Failed)
        assertEquals(listOf("base", "state"), calls)
    }

    @Test
    fun `entry cancels queued callbacks before their first dispatch`() = runTest(testDispatcher) {
        var starts = 0
        val vm = createViewModel(runDiscovery = { starts++ })
        vm.retry()
        vm.connectToHost("192.168.1.1")
        vm.refreshNow()
        vm.enterDemo()
        vm.login("unused", passwordManagerId = "test-target")
        testScheduler.runCurrent()
        assertTrue(vm.demoActive.value)
        vm.exitDemo()
        testScheduler.runCurrent()
        assertEquals(0, starts)
        assertEquals(emptyList<String>(), calls)
        assertFalse(vm.uiState.value.isLoggingIn)
    }

    @Test
    fun `demo waits for discovery cleanup and blocks work while entering`() = runTest(testDispatcher) {
        val cleanup = CompletableDeferred<Unit>()
        var cancelled = false
        val vm = createViewModel(runDiscovery = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
                withContext(NonCancellable) { cleanup.await() }
            }
        })
        testScheduler.runCurrent()
        vm.enterDemo()
        testScheduler.runCurrent()
        assertTrue(cancelled)
        assertFalse(vm.demoActive.value)
        vm.connectToHost("192.168.1.1")
        vm.login("unused", passwordManagerId = "test-target")
        assertEquals(RefreshResult.Busy, vm.pollOnce())
        cleanup.complete(Unit)
        testScheduler.runCurrent()
        assertTrue(vm.demoActive.value)
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `exit while entry is pending cannot reopen demo or restart discovery`() = runTest(testDispatcher) {
        var discoveries = 0
        val vm = createViewModel(runDiscovery = { discoveries++; awaitCancellation() })
        testScheduler.runCurrent()
        vm.enterDemo()
        vm.exitDemo()
        testScheduler.runCurrent()
        assertFalse(vm.demoActive.value)
        assertEquals(1, discoveries)
        assertEquals(AuthState.LoggedOut, vm.uiState.value.auth)
        vm.retry()
        testScheduler.runCurrent()
        assertEquals(2, discoveries)
    }

    @Test
    fun `an in-flight lifecycle poll stops before demo becomes visible`() = runTest(testDispatcher) {
        var stopped = false
        beforeStateResult = {
            try {
                awaitCancellation()
            } finally {
                stopped = true
            }
        }
        val vm = createViewModel()
        val poll = async { vm.pollOnce() }
        testScheduler.runCurrent()
        assertEquals(listOf("state"), calls)
        vm.enterDemo()
        testScheduler.runCurrent()
        assertTrue(stopped)
        assertTrue(poll.isCancelled)
        assertTrue(vm.demoActive.value)
        assertFalse(repository.state.value.isRefreshing)
        assertEquals(RefreshResult.Busy, vm.pollOnce())
        assertEquals(listOf("state"), calls)
    }

    @Test
    fun `a cancelled manual connection cannot deliver a late failure`() = runTest(testDispatcher) {
        var cancelled = false
        beforeBaseResult = {
            try {
                awaitCancellation()
            } catch (_: CancellationException) {
                cancelled = true // Simulate an adapter returning a result despite cancellation.
            }
        }
        val vm = createViewModel()
        vm.connectToHost("192.168.1.1")
        testScheduler.runCurrent()
        assertEquals(listOf("base"), calls)
        vm.enterDemo()
        testScheduler.runCurrent()
        assertTrue(cancelled)
        assertTrue(vm.demoActive.value)
        vm.exitDemo()
        testScheduler.runCurrent()
        assertNull(vm.uiState.value.loginFailure)
        assertEquals(AuthState.LoggedOut, vm.uiState.value.auth)
    }

    @Test
    fun `queued and ongoing real login deny demo without being interrupted`() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        beforeBaseResult = { gate.await() }
        val vm = createViewModel()
        vm.login("unused", passwordManagerId = "test-target")
        vm.enterDemo()
        testScheduler.runCurrent()
        assertTrue(vm.uiState.value.isLoggingIn)
        assertEquals(listOf("base"), calls)
        assertFalse(vm.demoActive.value)
        vm.enterDemo()
        testScheduler.runCurrent()
        assertFalse(vm.demoActive.value)
        gate.complete(Unit)
        testScheduler.runCurrent()
        assertFalse(vm.uiState.value.isLoggingIn)
        assertNotNull(vm.uiState.value.loginFailure)
        vm.enterDemo()
        testScheduler.runCurrent()
        assertTrue(vm.demoActive.value)
    }
}
