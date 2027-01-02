package com.qusay.netiscontroller.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.qusay.netiscontroller.data.local.RouterSnapshotDao
import com.qusay.netiscontroller.data.prefs.AppAppearance
import com.qusay.netiscontroller.data.prefs.AppLanguage
import com.qusay.netiscontroller.data.prefs.RouterPreferences
import com.qusay.netiscontroller.data.repository.DeviceRepository
import com.qusay.netiscontroller.data.repository.FakeDeviceDao
import com.qusay.netiscontroller.data.repository.FakeDeviceEventNotifier
import com.qusay.netiscontroller.data.repository.FakeDeviceObservationDao
import com.qusay.netiscontroller.data.repository.FakeRouterSnapshotDao
import com.qusay.netiscontroller.data.repository.FakeUsageStore
import com.qusay.netiscontroller.data.repository.RouterRepository
import com.qusay.netiscontroller.data.repository.RouterSnapshotStore
import com.qusay.netiscontroller.data.repository.UsageRepository
import com.qusay.netiscontroller.data.router.FakeCredentialStore
import com.qusay.netiscontroller.data.router.GatewayCandidateSource
import com.qusay.netiscontroller.data.router.GatewayDiscovery
import com.qusay.netiscontroller.data.router.InMemoryCookieJar
import com.qusay.netiscontroller.data.router.NetisCgiClient
import com.qusay.netiscontroller.data.router.NetisRouterApi
import com.qusay.netiscontroller.data.router.RouterApi
import com.qusay.netiscontroller.data.router.SessionManager
import com.qusay.netiscontroller.data.router.TestOkHttp
import com.qusay.netiscontroller.data.security.BiometricRouterHint
import com.qusay.netiscontroller.data.security.BiometricRouterHintStore
import com.qusay.netiscontroller.platform.AppLocaleSync
import com.qusay.netiscontroller.platform.LiveWorkGate
import com.qusay.netiscontroller.platform.PlatformLocaleController
import com.qusay.netiscontroller.testutil.InMemoryPreferencesDataStore
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
abstract class AppViewModelFixture {

    protected val testDispatcher = StandardTestDispatcher()
    protected lateinit var viewModelStore: ViewModelStore
    private lateinit var repoScope: CoroutineScope
    protected lateinit var prefs: RouterPreferences
    protected lateinit var session: SessionManager
    protected val credentials = FakeCredentialStore()
    protected val biometricRouterHints = FakeBiometricRouterHintStore()
    protected val workGate = LiveWorkGate()
    protected lateinit var repository: RouterRepository
    private lateinit var localeSync: AppLocaleSync

    protected open fun routerApi(client: NetisCgiClient): RouterApi = NetisRouterApi(client)
    protected open fun snapshotDao(): RouterSnapshotDao = FakeRouterSnapshotDao()
    protected open fun preferenceStore(): DataStore<Preferences> = InMemoryPreferencesDataStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModelStore = ViewModelStore()
        repoScope = CoroutineScope(testDispatcher + SupervisorJob())
        val jar = InMemoryCookieJar()
        val client = NetisCgiClient(TestOkHttp.client().newBuilder().cookieJar(jar).build(), jar)
        val api = routerApi(client)
        prefs = RouterPreferences(preferenceStore())
        val discovery = GatewayDiscovery(GatewayCandidateSource { emptyList() }, client, api, prefs)
        session = SessionManager(client, api, credentials, prefs, discovery)
        val store = RouterSnapshotStore(snapshotDao())
        val deviceRepository = DeviceRepository(
            deviceDao = FakeDeviceDao(),
            observationDao = FakeDeviceObservationDao(),
            snapshotStore = store,
            clock = Clock { 1_000L },
            notifier = FakeDeviceEventNotifier(),
            scope = repoScope,
        )
        val usageRepository = UsageRepository(
            FakeUsageStore(),
            Clock { 1_000L },
            ZoneOffset.UTC,
            prefs,
        )
        repository = RouterRepository(
            session, api, store, deviceRepository, usageRepository, Clock { 1_000L }, repoScope, workGate,
        )
        localeSync = AppLocaleSync(
            prefs = prefs,
            platform = object : PlatformLocaleController {
                override val supportsSystemPerAppSettings = false
                override fun currentApplicationLanguageTag(): String? = null
                override fun setApplicationLanguage(language: AppLanguage) = Unit
                override fun syncNotificationChannels(appearance: AppAppearance) = Unit
            },
        )
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        repoScope.cancel()
        Dispatchers.resetMain()
    }

    protected fun createViewModel(
        observeNetworkChanges: () -> Flow<Unit> = { MutableSharedFlow() },
        isLocalNetworkAvailable: () -> Boolean = { true },
        runDiscovery: suspend () -> Unit = {},
    ): AppViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = AppViewModel(
                repo = repository,
                session = session,
                prefs = prefs,
                biometricRouterHints = biometricRouterHints,
                localeSync = localeSync,
                observeNetworkChanges = observeNetworkChanges,
                isLocalNetworkAvailable = isLocalNetworkAvailable,
                runDiscovery = runDiscovery,
                workGate = workGate,
            ) as T
        }
        return ViewModelProvider(viewModelStore, factory)[AppViewModel::class.java]
    }
}

private class FakeBiometricRouterHintStore : BiometricRouterHintStore {
    var hint: BiometricRouterHint? = null

    override fun loadLastBiometricRouter(): BiometricRouterHint? = hint

    override fun saveLastBiometricRouter(hint: BiometricRouterHint): Boolean {
        this.hint = hint
        return true
    }

    override fun clearLastBiometricRouter() {
        hint = null
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest : AppViewModelFixture() {

    @Test
    fun `cold start restores the last biometric router before discovery`() = runTest(testDispatcher) {
        biometricRouterHints.hint = BiometricRouterHint(
            lastBiometricRouterKey = "admin@192.168.1.1/abcdef012345",
            lastRouterAddress = "192.168.1.1",
            lastRouterModel = "WF2409E",
        )

        val vm = createViewModel(isLocalNetworkAvailable = { false })
        testScheduler.runCurrent()

        assertEquals("192.168.1.1", vm.uiState.value.detectedHost)
        assertEquals("WF2409E", vm.uiState.value.detectedModel)
        assertEquals("admin@192.168.1.1/abcdef012345", vm.uiState.value.passwordManagerId)
    }

    @Test
    fun `unavailable settings cannot trigger a prompt and the same observer recovers`() = runTest(testDispatcher) {
        val saved = InMemoryPreferencesDataStore()
        var unavailable = true
        var reads = 0
        prefs = RouterPreferences(object : DataStore<Preferences> by saved {
            override val data = flow {
                reads++
                if (unavailable) throw IOException()
                emitAll(saved.data)
            }
        })
        prefs.setNewDeviceNotifications(false)
        prefs.setBackgroundMonitoring(true)
        prefs.setDailyUsageLimitMiB(500)
        val vm = createViewModel(isLocalNetworkAvailable = { false })
        testScheduler.runCurrent()
        assertTrue(reads > 0)
        assertFalse(vm.notificationsEnabled.value)
        unavailable = false
        advanceUntilIdle()
        assertTrue(vm.notificationsEnabled.value) // Recovered daily limit, not device alerts.
        prefs.setBackgroundMonitoring(false)
        advanceUntilIdle()
        assertFalse(vm.notificationsEnabled.value)
    }

    @Test
    fun `rapid network changes cancel superseded in-flight discovery and complete only latest pass`() = runTest(testDispatcher) {
        val networkEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
        val gates = mutableListOf<CompletableDeferred<Unit>>()
        val started = AtomicInteger(0)
        val cancelled = AtomicInteger(0)
        val completed = AtomicInteger(0)
        val active = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)

        val vm = createViewModel(
            observeNetworkChanges = { networkEvents },
            isLocalNetworkAvailable = { true },
            runDiscovery = {
                val nowActive = active.incrementAndGet()
                maxConcurrent.accumulateAndGet(nowActive, ::maxOf)
                val gate = CompletableDeferred<Unit>()
                gates += gate
                started.incrementAndGet()
                try {
                    gate.await()
                    completed.incrementAndGet()
                } catch (e: CancellationException) {
                    cancelled.incrementAndGet()
                    throw e
                } finally {
                    active.decrementAndGet()
                }
            },
        )

        testScheduler.runCurrent()
        assertEquals(1, started.get())

        // Emit rapid network flaps while the initial discovery is still suspended.
        networkEvents.emit(Unit)
        testScheduler.runCurrent()
        networkEvents.emit(Unit)
        testScheduler.runCurrent()
        networkEvents.emit(Unit)
        testScheduler.runCurrent()

        // Never overlaps two discoveries concurrently, and cancels every superseded pass.
        assertEquals(1, maxConcurrent.get())
        assertEquals(1, active.get())
        assertEquals(started.get() - 1, cancelled.get())
        assertEquals(0, completed.get())

        // Unblock only the latest pass; it finishes cleanly.
        gates.last().complete(Unit)
        advanceUntilIdle()

        assertEquals(1, completed.get())
        assertEquals(0, active.get())
        assertFalse(vm.uiState.value.isLoggingIn)
    }

    @Test
    fun `connectToHost cancels in-flight discovery`() = runTest(testDispatcher) {
        val cancelled = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()

        val vm = createViewModel(
            runDiscovery = {
                try {
                    gate.await()
                } catch (e: CancellationException) {
                    cancelled.incrementAndGet()
                    throw e
                }
            },
        )

        testScheduler.runCurrent()
        assertEquals(0, cancelled.get())

        // connectToHost cancels in-flight discovery immediately before launching the connect call.
        vm.connectToHost("127.0.0.1")
        viewModelStore.clear()
        testScheduler.runCurrent()
        assertEquals(1, cancelled.get())
    }

    @Test
    fun `retry cancels stuck discovery and runs a fresh pass`() = runTest(testDispatcher) {
        val gates = mutableListOf<CompletableDeferred<Unit>>()
        val cancelled = AtomicInteger(0)
        val completed = AtomicInteger(0)

        val vm = createViewModel(
            runDiscovery = {
                val gate = CompletableDeferred<Unit>()
                gates += gate
                try {
                    gate.await()
                    completed.incrementAndGet()
                } catch (e: CancellationException) {
                    cancelled.incrementAndGet()
                    throw e
                }
            },
        )

        testScheduler.runCurrent()
        assertEquals(1, gates.size)

        vm.retry()
        testScheduler.runCurrent()
        assertEquals(1, cancelled.get())
        assertEquals(2, gates.size)

        gates.last().complete(Unit)
        advanceUntilIdle()
        assertEquals(1, completed.get())
    }

    @Test
    fun `notificationsEnabled tracks device alerts and background daily limit`() = runTest(testDispatcher) {
        val vm = createViewModel(isLocalNetworkAvailable = { false })
        advanceUntilIdle()
        // Default newDeviceNotifications = true
        assertTrue(vm.notificationsEnabled.value)

        prefs.setNewDeviceNotifications(false)
        advanceUntilIdle()
        assertFalse(vm.notificationsEnabled.value)

        prefs.setBackgroundMonitoring(true)
        advanceUntilIdle()
        assertFalse(vm.notificationsEnabled.value)

        prefs.setDailyUsageLimitMiB(500)
        advanceUntilIdle()
        assertTrue(vm.notificationsEnabled.value)
    }
}
