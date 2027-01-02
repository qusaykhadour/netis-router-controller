package com.qusay.netiscontroller.data.repository

import com.qusay.netiscontroller.data.local.DeviceDao
import com.qusay.netiscontroller.data.local.DeviceEntity
import com.qusay.netiscontroller.data.local.DeviceObservationDao
import com.qusay.netiscontroller.data.local.DeviceObservationEntity
import com.qusay.netiscontroller.data.local.RouterSnapshotDao
import com.qusay.netiscontroller.data.local.RouterSnapshotEntity
import com.qusay.netiscontroller.domain.devices.DeviceConnection
import com.qusay.netiscontroller.domain.devices.DeviceStatus
import com.qusay.netiscontroller.domain.devices.DevicesSyncSnapshot
import com.qusay.netiscontroller.domain.devices.KnownDeviceView
import com.qusay.netiscontroller.domain.devices.MergedClient
import com.qusay.netiscontroller.domain.model.SnapshotKey
import com.qusay.netiscontroller.domain.notifications.DeviceEventNotifier
import com.qusay.netiscontroller.util.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FakeDeviceDao : DeviceDao {
    private val rows = MutableStateFlow<Map<String, DeviceEntity>>(emptyMap())

    fun all(): List<DeviceEntity> = rows.value.values.toList()

    private fun sorted(list: Collection<DeviceEntity>): List<DeviceEntity> = list.sortedBy {
        (it.customName ?: it.lastHostname ?: it.mac).lowercase()
    }

    override fun observeAll(): Flow<List<DeviceEntity>> = rows.map { sorted(it.values) }

    override fun observe(mac: String): Flow<DeviceEntity?> = rows.map { it[mac] }

    override suspend fun get(mac: String): DeviceEntity? = rows.value[mac]

    override suspend fun allMacs(): List<String> = rows.value.keys.toList()

    override suspend fun upsert(device: DeviceEntity) {
        rows.value = rows.value + (device.mac to device)
    }

    override suspend fun updateMetadata(mac: String, name: String?, category: String?, icon: String?) {
        val existing = rows.value[mac] ?: return
        rows.value = rows.value + (mac to existing.copy(customName = name, category = category, icon = icon))
    }

    override suspend fun clear() {
        rows.value = emptyMap()
    }
}

class FakeDeviceObservationDao : DeviceObservationDao {
    val rows = mutableListOf<DeviceObservationEntity>()
    private var nextId = 1L

    override suspend fun insert(obs: DeviceObservationEntity) {
        rows.add(obs.copy(id = nextId++))
    }

    override suspend fun deleteOlderThan(cutoff: Long) {
        rows.removeAll { it.ts < cutoff }
    }

    override suspend fun latest(mac: String): DeviceObservationEntity? =
        rows.filter { it.mac == mac }.maxByOrNull { it.ts }

    override suspend fun clear() {
        rows.clear()
    }
}

class FakeDeviceEventNotifier : DeviceEventNotifier {
    val calls = mutableListOf<List<KnownDeviceView>>()

    override suspend fun notifyNewDevices(devices: List<KnownDeviceView>) {
        calls.add(devices)
    }
}

class DeviceRepositoryTest {

    private lateinit var deviceDao: FakeDeviceDao
    private lateinit var observationDao: FakeDeviceObservationDao
    private lateinit var snapshotDao: FakeRouterSnapshotDao
    private lateinit var store: RouterSnapshotStore
    private lateinit var notifier: FakeDeviceEventNotifier
    private lateinit var scope: CoroutineScope
    private var now = 1_000_000L
    private lateinit var repository: DeviceRepository

    @Before
    fun setUp() {
        deviceDao = FakeDeviceDao()
        observationDao = FakeDeviceObservationDao()
        snapshotDao = FakeRouterSnapshotDao()
        store = RouterSnapshotStore(snapshotDao)
        notifier = FakeDeviceEventNotifier()
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        repository = DeviceRepository(
            deviceDao = deviceDao,
            observationDao = observationDao,
            snapshotStore = store,
            clock = Clock { now },
            notifier = notifier,
            scope = scope,
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun merged(
        mac: String,
        hostname: String? = null,
        ip: String? = null,
        connection: DeviceConnection = DeviceConnection.WIFI,
        ssid: String? = null,
        rssi: Int? = null,
        txPackets: Long? = null,
        rxPackets: Long? = null,
        isRandomMac: Boolean = false,
    ) = MergedClient(
        mac = mac,
        ip = ip,
        hostname = hostname,
        commentRawB64 = null,
        connection = connection,
        ssid = ssid,
        rssi = rssi,
        txPackets = txPackets,
        rxPackets = rxPackets,
        isQos = false,
        qosIndex = null,
        isRandomMac = isRandomMac,
    )

    private val deviceA = merged("aa:bb:cc:dd:ee:01", "Alpha", "192.168.1.10", ssid = "Elia110", rssi = 60, txPackets = 10, rxPackets = 20)
    private val deviceB = merged("aa:bb:cc:dd:ee:02", "Beta", "192.168.1.11")
    private val deviceC = merged("aa:bb:cc:dd:ee:03", null, "192.168.1.12", connection = DeviceConnection.ETHERNET_OR_OTHER)

    @Test
    fun `first sync reports all devices as new stores them and notifies once`() = runBlocking {
        val result = repository.sync(listOf(deviceA, deviceB, deviceC), now)

        assertEquals(3, result.newDevices.size)
        assertEquals(3, result.totalKnown)
        assertEquals(3, deviceDao.all().size)
        assertEquals(3, result.newDevices.map { it.mac }.toSet().size)

        val views = repository.devices.value
        assertEquals(3, views.size)
        assertTrue(views.all { it.status == DeviceStatus.ONLINE })
        val a = views.first { it.mac == deviceA.mac }
        assertEquals(now, a.firstSeen)
        assertEquals(now, a.lastSeen)
        assertEquals(now, a.lastSeenOnline)
        assertEquals("192.168.1.10", a.ip)
        assertEquals("Alpha", a.routerHostname)
        assertEquals("Alpha", a.displayName)
        assertEquals(DeviceConnection.WIFI, a.connection)
        assertEquals("Elia110", a.ssid)
        assertEquals(60, a.rssi)
        assertEquals(10L, a.txPackets)
        assertEquals(20L, a.rxPackets)
        assertEquals(DeviceConnection.ETHERNET_OR_OTHER, views.first { it.mac == deviceC.mac }.connection)

        val cached = store.get<DevicesSyncSnapshot>(SnapshotKey.DEVICES)
        assertNotNull(cached)
        assertEquals(now, cached!!.updatedAt)
        assertEquals(3, cached.value.activeCount)

        assertEquals(1, notifier.calls.size)
        assertEquals(3, notifier.calls.single().size)
    }

    @Test
    fun `second sync keeps metadata and firstSeen updates lastSeen without notifying`() = runBlocking {
        repository.sync(listOf(deviceA, deviceB, deviceC), now)
        repository.updateMetadata(deviceA.mac, "My Phone", "PHONE", "PHONE")

        now = 2_000_000L
        val result = repository.sync(listOf(deviceA.copy(hostname = "Alpha-New"), deviceB, deviceC), now)

        assertTrue(result.newDevices.isEmpty())
        assertEquals(3, result.totalKnown)
        assertEquals(1, notifier.calls.size)

        val entity = deviceDao.get(deviceA.mac)!!
        assertEquals("My Phone", entity.customName)
        assertEquals("PHONE", entity.category)
        assertEquals("PHONE", entity.icon)
        assertEquals(1_000_000L, entity.firstSeen)
        assertEquals(2_000_000L, entity.lastSeen)
        assertEquals(2_000_000L, entity.lastSeenOnline)
        assertEquals("Alpha-New", entity.lastHostname)

        val view = repository.devices.value.first { it.mac == deviceA.mac }
        assertEquals("My Phone", view.displayName)
        assertEquals("Alpha-New", view.routerHostname)
        assertEquals(DeviceStatus.ONLINE, view.status)
    }

    @Test
    fun `device missing from a later sync becomes offline but keeps its data`() = runBlocking {
        repository.sync(listOf(deviceA, deviceB, deviceC), now)

        now = 1_005_000L
        val result = repository.sync(listOf(deviceA, deviceB), now)

        assertTrue(result.newDevices.isEmpty())
        assertEquals(3, result.totalKnown)
        assertEquals(3, deviceDao.all().size)

        val c = repository.devices.value.first { it.mac == deviceC.mac }
        assertEquals(DeviceStatus.OFFLINE, c.status)
        assertEquals(1_000_000L, c.lastSeenOnline)
        assertEquals(1_000_000L, c.lastSeen)
        assertEquals("192.168.1.12", c.ip)
        assertEquals(DeviceStatus.ONLINE, repository.devices.value.first { it.mac == deviceA.mac }.status)

        val cached = store.get<DevicesSyncSnapshot>(SnapshotKey.DEVICES)!!
        assertEquals(2, cached.value.activeCount)
        assertEquals(now, cached.updatedAt)
    }

    @Test
    fun `updateMetadata stores null for blank values and displayName falls back`() = runBlocking {
        repository.sync(listOf(deviceA, deviceB, deviceC), now)
        assertEquals("Beta", repository.devices.value.first { it.mac == deviceB.mac }.displayName)

        repository.updateMetadata(deviceB.mac, "  ", "", "   ")
        val b = deviceDao.get(deviceB.mac)!!
        assertNull(b.customName)
        assertNull(b.category)
        assertNull(b.icon)
        assertEquals("Beta", repository.devices.value.first { it.mac == deviceB.mac }.displayName)

        repository.updateMetadata(deviceC.mac, "  ", "", "")
        val c = deviceDao.get(deviceC.mac)!!
        assertNull(c.customName)
        assertNull(c.category)
        assertNull(c.icon)
        val cView = repository.devices.value.first { it.mac == deviceC.mac }
        assertNull(cView.routerHostname)
        assertNull(cView.displayName)

        repository.updateMetadata(deviceC.mac, "Living Room TV", "TV", "TV")
        assertEquals("Living Room TV", repository.devices.value.first { it.mac == deviceC.mac }.displayName)
    }

    @Test
    fun `device seen more than 24 hours ago becomes stale on the same flow`() = runBlocking {
        repository.sync(listOf(deviceA), now)
        assertEquals(DeviceStatus.ONLINE, repository.devices.value.single().status)

        now = 1_000_000L + 24L * 60 * 60 * 1000 + 1
        repository.sync(emptyList(), now)

        val view = repository.devices.value.single()
        assertEquals(DeviceStatus.STALE, view.status)
        assertEquals(1_000_000L, view.lastSeenOnline)
    }

    @Test
    fun `observations are throttled to five minutes and older than seven days are deleted`() = runBlocking {
        // Pre-existing old observation that must be pruned.
        observationDao.insert(
            DeviceObservationEntity(mac = "aa:bb:cc:dd:ee:99", ts = now - 8L * 24 * 60 * 60 * 1000, online = true),
        )

        repository.sync(listOf(deviceA), now)
        assertEquals(1, observationDao.rows.size)
        assertEquals(now, observationDao.rows.single().ts)
        assertTrue(observationDao.rows.single().online)
        assertEquals("192.168.1.10", observationDao.rows.single().ip)
        assertEquals("Elia110", observationDao.rows.single().ssid)

        now += 4 * 60 * 1000L
        repository.sync(listOf(deviceA), now)
        assertEquals(1, observationDao.rows.size)

        now += 1 * 60 * 1000L
        repository.sync(listOf(deviceA), now)
        assertEquals(2, observationDao.rows.size)
        assertEquals(now, observationDao.rows.maxByOrNull { it.ts }!!.ts)
    }

    @Test
    fun `observation exactly at seven day cutoff is retained while older row is deleted`() = runBlocking {
        val cutoff = now - DeviceRepository.OBSERVATION_RETENTION_MS
        observationDao.insert(
            DeviceObservationEntity(mac = "aa:bb:cc:dd:ee:98", ts = cutoff - 1, online = true),
        )
        observationDao.insert(
            DeviceObservationEntity(mac = "aa:bb:cc:dd:ee:97", ts = cutoff, online = true),
        )

        repository.sync(listOf(deviceA), now)

        assertEquals(setOf(cutoff, now), observationDao.rows.map { it.ts }.toSet())
        assertTrue(observationDao.rows.any { it.mac == "aa:bb:cc:dd:ee:97" && it.ts == cutoff })
        assertTrue(observationDao.rows.none { it.mac == "aa:bb:cc:dd:ee:98" })
    }

    @Test
    fun `late snapshot failure rolls back sync and retry still notifies for new devices`() = runBlocking {
        checkLateFailure(clear = false)
    }

    @Test
    fun `late snapshot failure rolls back clear and retry clears all device state`() = runBlocking {
        checkLateFailure(clear = true)
    }

    private suspend fun checkLateFailure(clear: Boolean) {
        repository.sync(listOf(deviceA), now)
        repository.updateMetadata(deviceA.mac, "custom", null, null)
        val devices = deviceDao.all()
        val observations = observationDao.rows.toList()
        val snapshot = snapshotDao.get(SnapshotKey.DEVICES.key)
        now += DeviceRepository.OBSERVATION_RETENTION_MS + 1
        val failure = IllegalStateException("snapshot write failed")
        var fail = true
        val snapshots = object : RouterSnapshotDao by snapshotDao {
            override suspend fun put(entity: RouterSnapshotEntity) {
                if (fail) {
                    assertEquals(SnapshotKey.DEVICES.key, entity.key)
                    assertEquals(if (clear) 0 else 2, deviceDao.all().size)
                    assertEquals(if (clear) 0 else 2, observationDao.rows.size)
                    throw failure
                }
                snapshotDao.put(entity)
            }
        }
        // Model the Room boundary only. The injected failure is before snapshot mutation.
        val transactionalDao = object : DeviceDao by deviceDao {
            override suspend fun writeDeviceState(block: suspend () -> Unit) {
                val priorDevices = deviceDao.all()
                val priorObservations = observationDao.rows.toList()
                try {
                    block()
                    assertEquals(1, notifier.calls.size) // Never notify inside the transaction.
                } catch (error: Throwable) {
                    deviceDao.clear()
                    for (device in priorDevices) deviceDao.upsert(device)
                    observationDao.rows.clear()
                    observationDao.rows.addAll(priorObservations)
                    throw error
                }
            }
        }
        val subject = DeviceRepository(transactionalDao, observationDao, RouterSnapshotStore(snapshots),
            Clock { now }, notifier, scope)
        suspend fun write() {
            if (clear) subject.clear() else subject.sync(listOf(deviceA, deviceB), now)
        }
        assertEquals(failure, runCatching { write() }.exceptionOrNull())
        assertEquals(devices, deviceDao.all())
        assertEquals(observations, observationDao.rows)
        assertEquals(snapshot, snapshotDao.get(SnapshotKey.DEVICES.key))
        assertEquals(1, notifier.calls.size)

        fail = false
        write()
        val count = if (clear) 0 else 2
        assertEquals(count, deviceDao.all().size)
        assertEquals(count, observationDao.rows.size)
        val cached = store.get<DevicesSyncSnapshot>(SnapshotKey.DEVICES)!!
        assertEquals(count, cached.value.activeCount)
        assertEquals(now, cached.updatedAt)
        assertEquals(if (clear) 1 else 2, notifier.calls.size)
        if (!clear) assertEquals(deviceB.mac, notifier.calls.last().single().mac)
    }

    @Test
    fun `observeDevice returns the matching device or null`() = runBlocking {
        repository.sync(listOf(deviceA, deviceB), now)

        val view = repository.observeDevice(deviceA.mac).first()
        assertNotNull(view)
        assertEquals("Alpha", view!!.displayName)
        assertEquals(DeviceStatus.ONLINE, view.status)

        assertNull(repository.observeDevice("aa:bb:cc:dd:ee:ff").first())
    }

    @Test
    fun `loadCache reads the stored sync snapshot`() = runBlocking {
        repository.sync(listOf(deviceA), now)
        val otherScope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        val reloaded = DeviceRepository(deviceDao, observationDao, store, Clock { now }, notifier, otherScope)
        reloaded.loadCache()
        assertEquals(1, reloaded.devices.value.size)
        assertEquals(DeviceStatus.ONLINE, reloaded.devices.value.single().status)
        otherScope.cancel()
    }
}
