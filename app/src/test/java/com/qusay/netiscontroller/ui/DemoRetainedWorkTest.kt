package com.qusay.netiscontroller.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.local.DeviceDao
import com.qusay.netiscontroller.data.operations.OperationExecutor
import com.qusay.netiscontroller.data.operations.OperationReceipt
import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.OperationResult
import com.qusay.netiscontroller.data.operations.RouterOperationGateway
import com.qusay.netiscontroller.data.operations.RouterToolsGateway
import com.qusay.netiscontroller.data.operations.RouterWriteGate
import com.qusay.netiscontroller.data.repository.DeviceRepository
import com.qusay.netiscontroller.data.repository.FakeDeviceDao
import com.qusay.netiscontroller.data.repository.FakeDeviceEventNotifier
import com.qusay.netiscontroller.data.repository.FakeDeviceObservationDao
import com.qusay.netiscontroller.data.repository.FakeRouterSnapshotDao
import com.qusay.netiscontroller.data.repository.FakeUsageStore
import com.qusay.netiscontroller.data.repository.RouterSnapshotStore
import com.qusay.netiscontroller.data.repository.UsageRepository
import com.qusay.netiscontroller.data.router.ApiFailure
import com.qusay.netiscontroller.data.router.ApiResult
import com.qusay.netiscontroller.data.router.AuthState
import com.qusay.netiscontroller.data.router.BaseInfo
import com.qusay.netiscontroller.data.router.RouterState
import com.qusay.netiscontroller.data.router.RouterWriteTransport
import com.qusay.netiscontroller.ui.demo.DemoRouterFixtures
import com.qusay.netiscontroller.ui.demo.DemoStage
import com.qusay.netiscontroller.ui.screens.devices.DeviceDetailViewModel
import com.qusay.netiscontroller.ui.screens.devices.DevicesTabViewModel
import com.qusay.netiscontroller.util.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DemoRetainedWorkTest : DemoModeFixture() {
    private val device = DemoRouterFixtures.devices.first()
    private val usage = FakeUsageStore()
    private val clock = Clock { 1_000L }
    private var writes = 0
    private var metadata = 0
    private var afterVerified: suspend () -> Unit = {}

    private suspend fun TestScope.loginAndPrimeFilter(vm: AppViewModel) {
        val identity = DemoRouterFixtures.identity.copy(passwdRaw = "1")
        discoveredBase = BaseInfo(identity, true, emptyList())
        verifiedState = RouterState(identity, 1L, true, null, null, null, null, null, null, null,
            0, emptyList(), false, 0, emptyList(), emptyList(), null)
        filterResult = requireNotNull(DemoRouterFixtures.repository.filter)
        vm.connectToHost("192.168.1.10")
        testScheduler.runCurrent()
        vm.login("unused")
        // Legacy cleanup uses real IO. Let runTest bound the wait, not a virtual-time timeout.
        vm.uiState.first { !it.isLoggingIn && (it.auth is AuthState.LoggedIn || it.loginFailure != null) }
        assertTrue(session.authState.value is AuthState.LoggedIn)
        repository.refreshFilter()
        testScheduler.runCurrent()
        calls.clear()
    }

    private suspend fun TestScope.withDevices(
        usageClock: Clock = clock,
        zone: ZoneId = ZoneOffset.UTC,
        check: suspend (AppViewModel, DevicesTabViewModel, DeviceDetailViewModel) -> Unit,
    ) {
        val dao = object : DeviceDao by FakeDeviceDao() {
            override suspend fun updateMetadata(mac: String, name: String?, category: String?, icon: String?) { metadata++ }
        }
        val devices = DeviceRepository(dao, FakeDeviceObservationDao(), RouterSnapshotStore(FakeRouterSnapshotDao()),
            clock, FakeDeviceEventNotifier(), backgroundScope)
        val executor = OperationExecutor(object : RouterOperationGateway {
            override suspend fun execute(request: OperationRequest): OperationResult {
                writes++
                afterVerified() // Model the gap after the session mutex is released, before the UI resumes.
                return OperationResult.Success(OperationReceipt("local"))
            }
        })
        val vm = createViewModel()
        val jobs = mutableListOf(vm.viewModelScope.coroutineContext.job)
        try {
            loginAndPrimeFilter(vm)
            val tab = DevicesTabViewModel(devices, repository, UsageRepository(usage, usageClock, zone, prefs),
                usageClock, zone, executor)
            jobs += tab.viewModelScope.coroutineContext.job
            val detail = DeviceDetailViewModel(SavedStateHandle(mapOf("mac" to device.mac)), devices, repository)
            jobs += detail.viewModelScope.coroutineContext.job
            check(vm, tab, detail)
        } finally {
            // Also drain a cancelled login if setup failed, before the fixture resets Main.
            jobs.forEach { it.cancel() }
            withContext(NonCancellable) { jobs.joinAll() }
        }
    }

    @Test fun `successful live action still performs one optional refresh`() = runTest(testDispatcher) {
        val verifying = CompletableDeferred<Unit>()
        val allowVerification = CompletableDeferred<Unit>()
        beforeStateResult = {
            verifying.complete(Unit)
            allowVerification.await()
        }
        val action = launch(start = CoroutineStart.UNDISPATCHED) {
            withDevices { _, tab, _ ->
                tab.toggleMacFilter(device)
                testScheduler.runCurrent()
                assertEquals(1, writes)
                assertEquals(listOf("filter"), calls)
                assertFalse(tab.macFilterActionRunning.value)
            }
        }
        try {
            verifying.await()
            assertEquals(AuthState.LoggingIn, session.authState.value)
            assertEquals(0, writes)
        } finally {
            allowVerification.complete(Unit)
        }
        action.join()
    }

    @Test fun `a completed action cannot start a filter read after logout and preview`() = runTest(testDispatcher) {
        withDevices { vm, tab, _ ->
            val release = CompletableDeferred<Unit>()
            afterVerified = { release.await() }
            tab.toggleMacFilter(device)
            testScheduler.runCurrent()
            assertEquals(1, writes)
            vm.logout(false)
            testScheduler.runCurrent()
            vm.enterDemo()
            testScheduler.runCurrent()
            release.complete(Unit)
            testScheduler.runCurrent()
            assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
            assertFalse(tab.macFilterActionRunning.value)
            assertTrue(calls.toString(), calls.isEmpty())
        }
    }

    @Test fun `expiry during optional filter refresh drains cleanup before preview`() = runTest(testDispatcher) {
        withDevices { vm, tab, _ ->
            val finish = CompletableDeferred<Unit>()
            beforeFilterResult = {
                try { awaitCancellation() } finally { withContext(NonCancellable) { finish.await() } }
            }
            val stageDuringCleanup = try {
                tab.toggleMacFilter(device)
                testScheduler.runCurrent()
                assertEquals(listOf("filter"), calls)
                session.authorized<Unit> { ApiResult.Failure(ApiFailure.SessionExpired) }
                assertTrue(session.authState.value is AuthState.SessionExpired)
                vm.enterDemo()
                testScheduler.runCurrent()
                vm.demoStage.value
            } finally {
                finish.complete(Unit)
            }
            testScheduler.runCurrent()
            assertEquals(DemoStage.ENTERING, stageDuringCleanup)
            assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
            assertFalse(tab.macFilterActionRunning.value)
        }
    }

    @Test fun `stale detail and tab callbacks cannot edit after logout`() = runTest(testDispatcher) {
        withDevices { vm, tab, detail ->
            detail.updateMetadata(device.mac, "live", null, null)
            testScheduler.runCurrent()
            assertEquals(1, metadata)
            vm.logout(false)
            testScheduler.runCurrent()
            vm.enterDemo()
            testScheduler.runCurrent()
            assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
            tab.updateMetadata(device.mac, "late", null, null)
            detail.updateMetadata(device.mac, "late", null, null)
            tab.toggleMacFilter(device)
            testScheduler.runCurrent()
            assertEquals(1 to 0, metadata to writes)
        }
    }

    @Test fun `usage subscription ends at disposal without the five second tail`() = runTest(testDispatcher) {
        withDevices { vm, tab, _ ->
            val collector = backgroundScope.launch { tab.todayUsage.collect() }
            testScheduler.runCurrent()
            assertEquals(1, usage.buckets.subscriptionCount.value)
            collector.cancel()
            vm.logout(false)
            testScheduler.runCurrent()
            vm.enterDemo()
            testScheduler.runCurrent()
            assertEquals(DemoStage.ACTIVE, vm.demoStage.value)
            assertEquals(0, usage.buckets.subscriptionCount.value)
        }
    }

    @Test fun todayRollsAtLocalMidnight() = checkTodayBoundary("2026-01-17", 24)

    @Test fun todayRollsAfterShortDstDay() = checkTodayBoundary("2026-03-08", 23)

    @Test fun todayRollsAfterLongDstDay() = checkTodayBoundary("2026-11-01", 25)

    private fun checkTodayBoundary(date: String, hours: Int) = runTest(testDispatcher) {
        val zone = ZoneId.of("America/New_York")
        val start = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()
        val length = hours * 3_600_000L
        val next = start + length
        var now = start
        val wall = Clock { now }
        withDevices(wall, zone) { _, tab, _ ->
            val writer = UsageRepository(usage, wall, zone, prefs)
            writer.recordSpeedReading(100L, start)
            writer.recordSpeedReading(100L, start + 5_000)
            val counts = mutableListOf<Int>()
            val counter = backgroundScope.launch { usage.buckets.subscriptionCount.collect { counts.add(it) } }
            val first = backgroundScope.launch { tab.todayUsage.collect() }
            val second = backgroundScope.launch { tab.todayUsage.collect() }
            testScheduler.runCurrent()
            val previous = requireNotNull(tab.todayUsage.value)
            assertEquals(start, previous.startInclusive)
            assertEquals(next, previous.endExclusive)
            assertTrue(previous.estimatedBytes > 0)
            assertEquals(1, usage.buckets.subscriptionCount.value)

            now = next - 1
            testScheduler.advanceTimeBy(length - 1)
            testScheduler.runCurrent()
            assertEquals(previous, tab.todayUsage.value)
            now = next
            testScheduler.advanceTimeBy(1)
            testScheduler.runCurrent()
            val current = requireNotNull(tab.todayUsage.value)
            assertEquals(next, current.startInclusive)
            assertEquals(next + 86_400_000L, current.endExclusive)
            assertEquals(0L, current.estimatedBytes)
            first.cancel()
            testScheduler.runCurrent()
            assertEquals(1, usage.buckets.subscriptionCount.value)
            writer.recordSpeedReading(200L, next)
            writer.recordSpeedReading(200L, next + 5_000)
            testScheduler.runCurrent()
            assertTrue(requireNotNull(tab.todayUsage.value).estimatedBytes > 0)
            second.cancel()
            testScheduler.runCurrent()
            assertEquals(listOf(0, 1, 0, 1, 0), counts)
            counter.cancel()
        }
    }

    @Test fun todayStartsOnDemandAndCatchesUpAfterPause() = runTest(testDispatcher) {
        val zone = ZoneId.of("Asia/Damascus")
        fun midnight(day: Int) = LocalDate.of(2026, 6, day).atStartOfDay(zone).toInstant().toEpochMilli()
        var now = midnight(1)
        withDevices(Clock { now }, zone) { _, tab, _ ->
            assertEquals(0, usage.buckets.subscriptionCount.value)
            now = midnight(2) + 1_000
            val first = backgroundScope.launch { tab.todayUsage.collect() }
            testScheduler.runCurrent()
            assertEquals(midnight(2), requireNotNull(tab.todayUsage.value).startInclusive)
            first.cancel()
            testScheduler.runCurrent()
            assertNull(tab.todayUsage.value)
            now = midnight(6) + 5_000
            testScheduler.advanceTimeBy(86_400_000L)
            testScheduler.runCurrent()
            assertEquals(0, usage.buckets.subscriptionCount.value)
            val seen = mutableListOf<Long>()
            val resumed = backgroundScope.launch {
                tab.todayUsage.collect { summary -> summary?.let { seen.add(it.startInclusive) } }
            }
            testScheduler.runCurrent()
            assertEquals(listOf(midnight(6)), seen)
            assertEquals(1, usage.buckets.subscriptionCount.value)
            now = midnight(7)
            testScheduler.advanceTimeBy(86_400_000L - 5_000)
            testScheduler.runCurrent()
            assertEquals(listOf(midnight(6), midnight(7)), seen)
            resumed.cancel()
            testScheduler.runCurrent()
            assertEquals(0, usage.buckets.subscriptionCount.value)
        }
    }

    @Test fun `diagnostic permission lost during delay prevents transport`() = runTest(testDispatcher) {
        var allowed = true
        val transport = object : RouterWriteTransport {
            override suspend fun postForm(path: String, fields: Map<String, String>): Nothing =
                error("Diagnostic transport reached after expiry")
        }
        val tools = RouterToolsGateway(transport, object : RouterWriteGate { override val enabled get() = allowed })
        val poll = launch { tools.observeDiagnostic(1).collect() }
        testScheduler.runCurrent()
        assertTrue(poll.isActive)
        allowed = false
        poll.join()
    }
}
